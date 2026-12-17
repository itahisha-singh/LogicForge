package com.logicforge.api;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.Map;
@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:testforge;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
class ApiTest {
 @Autowired MockMvc mvc; @Autowired ObjectMapper json;
 @Test void versionRoundTripAndComparison() throws Exception {
   var sample=mvc.perform(get("/api/examples/refund")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
   mvc.perform(post("/api/verify").contentType("application/json").content(sample)).andExpect(status().isOk()).andExpect(jsonPath("$.complete").value(true));
   var result=mvc.perform(post("/api/versions").contentType("application/json").content(json.writeValueAsString(Map.of("title","Baseline","model",json.readTree(sample))))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
   var id=json.readTree(result).get("id").asText();
   var fixed=mvc.perform(get("/api/examples/healthy")).andReturn().getResponse().getContentAsString();
   var repaired=mvc.perform(post("/api/versions").contentType("application/json").content(json.writeValueAsString(Map.of("title","Fix","model",json.readTree(fixed))))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
   var fixId=json.readTree(repaired).get("id").asText();
   mvc.perform(get("/api/versions")).andExpect(status().isOk()).andExpect(jsonPath("$[1].findings").value(3));
   mvc.perform(get("/api/versions/"+id)).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Baseline"));
   mvc.perform(get("/api/compare").param("baseline",id).param("candidate",fixId)).andExpect(status().isOk()).andExpect(jsonPath("$.resolved.length()").value(3)).andExpect(jsonPath("$.introduced.length()").value(0));
 }
}
