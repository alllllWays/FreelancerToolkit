package com.freelancer.toolkit.client;

import com.freelancer.toolkit.auth.entity.User;
import com.freelancer.toolkit.auth.repository.UserRepository;
import com.freelancer.toolkit.auth.service.JwtService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ClientControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    private String tokenFor(String email, String name) {
        User user = userRepository.save(User.builder()
                .email(email)
                .passwordHash("irrelevant")
                .name(name)
                .isActive(true)
                .build());
        return jwtService.generateAccessToken(user);
    }

    private String createClient(String token, String name) throws Exception {
        return mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private String extractId(String json) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        return mapper.readTree(json).at("/data/id").asText();
    }

    @Test
    void createClient_returns201WithBody() throws Exception {
        String token = tokenFor("client-create@example.com", "Tester");
        mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Acme Corp\",\"email\":\"acme@example.com\",\"phone\":\"123456\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.name").value("Acme Corp"))
                .andExpect(jsonPath("$.data.email").value("acme@example.com"))
                .andExpect(jsonPath("$.data.created_at").isNotEmpty());
    }

    @Test
    void createClient_blankName_returns400() throws Exception {
        String token = tokenFor("client-blank@example.com", "Tester");
        mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void fullCrudFlow() throws Exception {
        String token = tokenFor("client-crud@example.com", "Tester");

        // Create
        String createJson = createClient(token, "Initial Client");
        String id = extractId(createJson);

        // Read (detail)
        mockMvc.perform(get("/api/v1/clients/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Initial Client"));

        // Update
        mockMvc.perform(put("/api/v1/clients/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated Client\",\"phone\":\"999\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Updated Client"))
                .andExpect(jsonPath("$.data.phone").value("999"));

        // Delete (soft)
        mockMvc.perform(delete("/api/v1/clients/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // Get after delete -> 404
        mockMvc.perform(get("/api/v1/clients/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void crossUserAccess_returns404() throws Exception {
        String tokenA = tokenFor("userA@example.com", "A");
        String tokenB = tokenFor("userB@example.com", "B");

        String json = createClient(tokenA, "A's Client");
        String id = extractId(json);

        // B tries to read A's client -> 404 (not 403, no existence leak)
        mockMvc.perform(get("/api/v1/clients/" + id)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));

        // B tries to delete A's client -> 404
        mockMvc.perform(delete("/api/v1/clients/" + id)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // A can still read it
        mockMvc.perform(get("/api/v1/clients/" + id)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    @Test
    void listPaginationAndSearch() throws Exception {
        String token = tokenFor("client-list@example.com", "Tester");

        // Create 3 clients with distinct names
        createClient(token, "Alpha Corp");
        createClient(token, "Beta LLC");
        createClient(token, "Gamma Inc");

        // List default page
        mockMvc.perform(get("/api/v1/clients")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.total_pages").value(1))
                .andExpect(jsonPath("$.data.items", hasSize(3)));

        // Search by name
        mockMvc.perform(get("/api/v1/clients")
                        .param("search", "Beta")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("Beta LLC"));

        // Pagination boundary: page=1, size=2 -> 2 items, total_pages=2
        mockMvc.perform(get("/api/v1/clients")
                        .param("page", "1")
                        .param("size", "2")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items", hasSize(2)))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.total_pages").value(2));

        // size capped at 100
        mockMvc.perform(get("/api/v1/clients")
                        .param("size", "500")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.size").value(100));
    }

    @Test
    void listExcludesOtherUsersClients() throws Exception {
        String tokenA = tokenFor("listA@example.com", "A");
        String tokenB = tokenFor("listB@example.com", "B");

        createClient(tokenA, "A Client 1");
        createClient(tokenA, "A Client 2");
        createClient(tokenB, "B Client 1");

        mockMvc.perform(get("/api/v1/clients")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/v1/clients")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void listWithoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/clients"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }
}
