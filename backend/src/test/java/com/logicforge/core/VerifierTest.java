package com.logicforge.core;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.logicforge.core.Model.*;
class VerifierTest {
    private final Verifier verifier=new Verifier();
    private Model load(String sample) throws Exception {
        try(var stream=getClass().getResourceAsStream("/examples/"+sample+".json")){
            return new ObjectMapper().readValue(stream,Model.class);
        }
    }
    @Test void crossLayerBlockedByRule() throws Exception {
        var r=verifier.verifyScenario(load("refund"),Map.of("risk","suspicious","account","active"));
        assertTrue(r.complete()); assertEquals(1,r.findings().size());
        var f=r.findings().get(0); assertEquals("CROSS_LAYER_BLOCK",f.type());
        assertEquals("review",f.node()); assertEquals(2,f.witness().size());
        assertEquals("frozen",f.witness().get(1).values().get("account"));
        assertEquals(List.of("SEC-01"),f.rules());
    }
    @Test void rulesNotAlwaysResponsible() throws Exception {
        var r=verifier.verifyScenario(load("refund"),Map.of("risk","normal","account","frozen"));
        assertEquals("WORKFLOW_DEADLOCK",r.findings().get(0).type());
    }
    @Test void repairRemovesAllBlocks() throws Exception {
        var r=verifier.verify(load("healthy")); assertTrue(r.complete()); assertTrue(r.findings().isEmpty()); assertTrue(r.unreachable().isEmpty());
    }
    @Test void collisionHasTwoConflictingRules() throws Exception {
        var r=verifier.verify(load("collision"));
        assertTrue(r.findings().stream().anyMatch(f->f.type().equals("RULE_COLLISION") && f.rules().size()==2));
    }
    @Test void cycleRequiresMatchingFullState() throws Exception {
        var r=verifier.verify(load("loop")); assertTrue(r.findings().stream().anyMatch(f->f.type().equals("POSSIBLE_WORKFLOW_LOOP")));
        assertTrue(r.findings().stream().noneMatch(f->f.type().equals("WORKFLOW_DEADLOCK")));
    }
    @Test void oscillation() {
        Model m=new Model("Oscillation",Map.of("x",List.of("a","b")),List.of(
          new Rule("a","flip A",Map.of("x","a"),Map.of("x","b")),
          new Rule("b","flip B",Map.of("x","b"),Map.of("x","a"))
        ),"s",List.of(new Node("s","Start",false),new Node("t","Done",true)),List.of(new Transition("e","s","t","Next",Map.of(),Map.of())),List.of());
        assertEquals("RULE_OSCILLATION",verifier.verify(m).findings().get(0).type());
    }
    @Test void invariantAndUnreachable() {
        Model m=new Model("Invariant",Map.of("x",List.of("a","b")),List.of(),"s",
          List.of(new Node("s","Start",true),new Node("u","Unreachable",true)),List.of(),
          List.of(new Invariant("inv","s",Map.of(),Map.of("x","a"))));
        var r=verifier.verify(m); assertEquals(List.of("u"),r.unreachable()); assertEquals("INVARIANT_VIOLATION",r.findings().get(0).type());
    }
    @Test void rejectsUnknownValue() throws Exception {
        var m=load("refund"); assertThrows(IllegalArgumentException.class,()->verifier.verifyScenario(m,Map.of("risk","invalid","account","active")));
    }
    @Test void boundsAreExplicit() {
        Map<String,List<String>> d=new LinkedHashMap<>();
        for(int i=0;i<9;i++) d.put("x"+i,List.of("a","b"));
        var m=new Model("Bound",d,List.of(),"s",List.of(new Node("s","Start",true)),List.of(),List.of());
        var r=verifier.verify(m); assertEquals(512,r.possibleScenarios()); assertEquals(256,r.scenarios()); assertFalse(r.complete()); assertTrue(r.unreachable().isEmpty());
    }
}
