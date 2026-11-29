package com.busbuddy;

import com.busbuddy.dto.auth.AuthDtos.LoginRequest;
import com.busbuddy.dto.auth.AuthDtos.RegisterRequest;
import com.busbuddy.entity.Role;
import com.busbuddy.entity.RoleName;
import com.busbuddy.entity.User;
import com.busbuddy.repository.RoleRepository;
import com.busbuddy.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndSecurityIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUpRolesAndAdmin() {
        for (RoleName rn : RoleName.values()) {
            roleRepository.findByName(rn).orElseGet(() -> {
                Role r = new Role();
                r.setName(rn);
                r.setDescription(rn.name());
                return roleRepository.save(r);
            });
        }
        if (userRepository.findByEmailIgnoreCase("admin.test@busbuddy.demo").isEmpty()) {
            User admin = new User();
            admin.setFullName("Test Admin");
            admin.setEmail("admin.test@busbuddy.demo");
            admin.setPhone("9876543210");
            admin.setPasswordHash(passwordEncoder.encode("Admin@123"));
            admin.setRole(roleRepository.findByName(RoleName.ADMIN).orElseThrow());
            admin.setStatus("ACTIVE");
            userRepository.save(admin);
        }
    }

    @Test
    void customerRegistrationAndValidLoginAndUnauthorizedAdminCheck() throws Exception {
        RegisterRequest reg = new RegisterRequest("Test Customer", "cust.test@busbuddy.demo", "9876500001", "Pass@123", "Pune");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("CUSTOMER"));

        LoginRequest login = new LoginRequest("cust.test@busbuddy.demo", "Pass@123");
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn();

        String token = objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .path("data").path("token").asText();

        // Customer cannot access admin dashboard
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidLoginReturnsUnauthorized() throws Exception {
        LoginRequest bad = new LoginRequest("admin.test@busbuddy.demo", "WrongPass!");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(bad)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }
}
