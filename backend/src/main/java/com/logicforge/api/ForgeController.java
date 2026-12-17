package com.logicforge.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.logicforge.core.Model;
import com.logicforge.core.Verifier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
public class ForgeController {
    private final ObjectMapper json;
    private final JdbcTemplate db;
    private final Verifier verifier=new Verifier();
    public ForgeController(ObjectMapper json, JdbcTemplate db) { this.json=json; this.db=db; }
    public record Version(String id,String title,String createdAt,Model model,Verifier.Report report) {}
    public record VersionSummary(String id,String title,String createdAt,long findings,long witnessSteps) {}
    public record SaveRequest(String title, Model model) {}
    public record TestRequest(Model model,Map<String,String> initial,String type,String node,String detail,List<String> rules) {}
    public record Comparison(List<Verifier.Finding> introduced,List<Verifier.Finding> resolved,List<Verifier.Finding> unchanged,boolean conclusive) {}

    @GetMapping("/health") public Map<String,String> health() { return Map.of("status","ok"); }
    @GetMapping("/examples/{name}") public Model example(@PathVariable String name) throws Exception {
        Model.check(Set.of("refund","collision","loop","healthy").contains(name),"Unknown example");
        try(var input=new ClassPathResource("examples/"+name+".json").getInputStream()) { return json.readValue(input,Model.class); }
    }
    @PostMapping("/verify") public Verifier.Report verify(@RequestBody Model model) { return verifier.verify(model); }
    @GetMapping("/versions") public List<VersionSummary> versions() {
        return db.query("""
            SELECT v.id, v.title, v.created_at, COUNT(DISTINCT f.finding_index), COUNT(s.step_index)
            FROM model_version v
            LEFT JOIN verification_finding f ON f.version_id=v.id
            LEFT JOIN witness_step s ON s.version_id=f.version_id AND s.finding_index=f.finding_index
            GROUP BY v.id,v.title,v.created_at ORDER BY v.created_at DESC LIMIT 100
            """, (rs,i)->new VersionSummary(rs.getString(1),rs.getString(2),rs.getString(3),rs.getLong(4),rs.getLong(5)));
    }
    @PostMapping("/versions") @ResponseStatus(HttpStatus.CREATED) @Transactional(rollbackFor=Exception.class)
    public Version save(@RequestBody SaveRequest request) throws Exception {
        Model.check(request.title()!=null && !request.title().isBlank() && request.title().length()<=200,"Enter a version title (1–200 characters)");
        Model.check(request.model()!=null,"Missing model");
        Verifier.Report report=verifier.verify(request.model());
        Version version=new Version(UUID.randomUUID().toString(),request.title().strip(),Instant.now().toString(),request.model(),report);
        db.update("INSERT INTO model_version(id,title,created_at,model_json,report_json) VALUES (?,?,?,?,?)",
            version.id(),version.title(),version.createdAt(),json.writeValueAsString(version.model()),json.writeValueAsString(report));
        for (int i=0;i<report.findings().size();i++) {
            var f=report.findings().get(i);
            db.update("INSERT INTO verification_finding(version_id,finding_index,finding_type,state_id,detail,initial_json,rules_json) VALUES (?,?,?,?,?,?,?)",
                version.id(),i,f.type(),f.node(),f.detail(),json.writeValueAsString(f.initial()),json.writeValueAsString(f.rules()));
            for (int j=0;j<f.witness().size();j++) {
                var step=f.witness().get(j);
                db.update("INSERT INTO witness_step(version_id,finding_index,step_index,state_id,action_id,values_json,rules_json) VALUES (?,?,?,?,?,?,?)",
                    version.id(),i,j,step.node(),step.action(),json.writeValueAsString(step.values()),json.writeValueAsString(step.firedRules()));
            }
        }
        return version;
    }
    @GetMapping("/versions/{id}") public Version version(@PathVariable String id) {
        return db.query("SELECT id,title,created_at,model_json,report_json FROM model_version WHERE id=?",
            (rs,i)->{try {return new Version(rs.getString(1),rs.getString(2),rs.getString(3),json.readValue(rs.getString(4),Model.class),json.readValue(rs.getString(5),Verifier.Report.class));}
                catch(Exception e){throw new IllegalStateException("Stored snapshot is invalid",e);}},id)
            .stream().findFirst().orElseThrow(()->new NoSuchElementException("Version not found"));
    }
    private static String signature(Verifier.Finding f) { return f.type()+"|"+f.node()+"|"+f.detail()+"|"+f.rules(); }
    @GetMapping("/compare") public Comparison compare(@RequestParam String baseline,@RequestParam String candidate) {
        Verifier.Report old=version(baseline).report(), newer=version(candidate).report();
        var oldMap=old.findings().stream().collect(Collectors.toMap(ForgeController::signature,Function.identity(),(a,b)->a,LinkedHashMap::new));
        var newMap=newer.findings().stream().collect(Collectors.toMap(ForgeController::signature,Function.identity(),(a,b)->a,LinkedHashMap::new));
        return new Comparison(newMap.entrySet().stream().filter(e->!oldMap.containsKey(e.getKey())).map(Map.Entry::getValue).toList(),
            oldMap.entrySet().stream().filter(e->!newMap.containsKey(e.getKey())).map(Map.Entry::getValue).toList(),
            newMap.entrySet().stream().filter(e->oldMap.containsKey(e.getKey())).map(Map.Entry::getValue).toList(),
            old.complete() && newer.complete() && old.findingsOmitted()==0 && newer.findingsOmitted()==0);
    }
    @PostMapping(value="/regression-test",produces=MediaType.TEXT_PLAIN_VALUE)
    public String test(@RequestBody TestRequest req) throws Exception {
        var report=verifier.verifyScenario(req.model(),req.initial());
        var match=report.findings().stream().filter(f->Objects.equals(f.type(),req.type()) && Objects.equals(f.node(),req.node()) && Objects.equals(f.detail(),req.detail()) && Objects.equals(f.rules(),req.rules())).findFirst().orElseThrow(()->new IllegalArgumentException("Finding no longer reproduces in this model"));
        Model.check(!match.type().equals("RULE_LIMIT"),"Inconclusive limits are not regression failures");
        String encoded=Base64.getEncoder().encodeToString(json.writeValueAsBytes(req.model()));
        String scenario=Base64.getEncoder().encodeToString(json.writeValueAsBytes(req.initial()));
        String signatureEncoded=Base64.getEncoder().encodeToString(signature(match).getBytes(StandardCharsets.UTF_8));
        return """
            package com.logicforge.core;

            import com.fasterxml.jackson.databind.ObjectMapper;
            import com.fasterxml.jackson.core.type.TypeReference;
            import java.util.*;
            import java.nio.charset.StandardCharsets;
            import org.junit.jupiter.api.Test;
            import static org.junit.jupiter.api.Assertions.*;

            class GeneratedRegressionTest {
                private final ObjectMapper json = new ObjectMapper();
                private static String decode(String s) {
                    return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
                }
                // Snapshot of the failing model. Replace this with the corrected model after repair.
                @Test void originalFailureMustNotRecur() throws Exception {
                    Model model = json.readValue(decode("%s"), Model.class);
                    Map<String,String> initial = json.readValue(decode("%s"), new TypeReference<>() {});
                    String expected = decode("%s");
                    Verifier.Report report = new Verifier().verifyScenario(model, initial);
                    assertTrue(report.complete() && report.findingsOmitted()==0, "Verification incomplete");
                    assertFalse(report.findings().stream().anyMatch(f ->
                        (f.type()+"|"+f.node()+"|"+f.detail()+"|"+f.rules()).equals(expected)),
                        "Original issue remains reproducible");
                }
            }
            """.formatted(encoded,scenario,signatureEncoded);
    }
}
