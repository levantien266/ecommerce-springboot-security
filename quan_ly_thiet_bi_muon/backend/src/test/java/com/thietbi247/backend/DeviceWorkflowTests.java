package com.thietbi247.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thietbi247.backend.entity.Device;
import com.thietbi247.backend.entity.User;
import com.thietbi247.backend.repository.DeviceRepository;
import com.thietbi247.backend.repository.RoleRepository;
import com.thietbi247.backend.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class DeviceWorkflowTests {
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired DeviceRepository devices;
    @Autowired PasswordEncoder encoder;
    @Autowired EntityManager entityManager;
    @Autowired ObjectMapper json;
    MockMvc api;

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context, @Autowired FilterChainProxy security) {
        api = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
    }

    private String login(String role) throws Exception {
        String username = UUID.randomUUID().toString();
        String password = UUID.randomUUID().toString();
        users.saveAndFlush(User.builder().userName(username).password(encoder.encode(password))
                .roles(Set.of(roles.findById(role).orElseThrow())).build());
        var response = api.perform(post("/api/auth/token").contentType(APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.token").isNotEmpty())
                .andReturn().getResponse();
        return "Bearer " + json.readTree(response.getContentAsByteArray()).at("/data/token").asText();
    }

    @Test
    void approvalListRequiresAdminRole() throws Exception {
        String path = "/api/admin/approval";
        api.perform(get(path).header("Authorization", login("EMPLOYEE")))
                .andExpect(status().isForbidden());
        api.perform(get(path).header("Authorization", login("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void adminEditsExistingUserWithoutChangingPasswordOrCreatingAnotherUser() throws Exception {
        String authorization = login("ADMIN");
        String name = UUID.randomUUID().toString();
        String encoded = encoder.encode(UUID.randomUUID().toString());
        User user = users.saveAndFlush(User.builder().userName(name).email(name + "@example.org")
                .password(encoded).roles(Set.of(roles.findById("EMPLOYEE").orElseThrow())).build());
        long count = users.count();
        String email = name + "@example.net";
        api.perform(put("/api/admin/employee/{id}", user.getId()).header("Authorization", authorization)
                        .contentType(APPLICATION_JSON).content(json.writeValueAsBytes(Map.of(
                                "userName", name, "email", email, "roles", Set.of("TECHNICIAN")))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(user.getId()));
        entityManager.flush();
        entityManager.clear();
        User updated = users.findById(user.getId()).orElseThrow();
        assertThat(users.count()).isEqualTo(count);
        assertThat(updated.getEmail()).isEqualTo(email);
        assertThat(updated.getRoles()).extracting("name").containsExactly("TECHNICIAN");
        assertThat(updated.getPassword().equals(encoded)).isTrue();
    }

    @Test
    void employeeCanBorrowWithFutureDueDateButNotWithPastDueDate() throws Exception {
        String authorization = login("EMPLOYEE");
        Device device = devices.saveAndFlush(Device.builder().productName("Monitor").quantity(1).build());
        var now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        for (var date : new LocalDateTime[]{now.minusHours(1), now.plusDays(1)}) {
            var result = api.perform(post("/api/admin/request_borrow").header("Authorization", authorization)
                    .contentType(APPLICATION_JSON).content(json.writeValueAsBytes(Map.of(
                            "borrowReason", "Meeting", "device_id", device.getId(), "dueDate", date.toString()))));
            if (date.isBefore(now)) {
                result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(1006));
            } else {
                result.andExpect(status().isCreated()).andExpect(jsonPath("$.data.device.id").value(device.getId()));
            }
        }
    }
}
