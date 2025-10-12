package com.dat.backend.authservice.service;

import com.dat.backend.authservice.dto.AuthRequest;
import com.dat.backend.authservice.dto.LoginResponse;
import com.dat.backend.authservice.dto.RegisterResponse;
import com.dat.backend.authservice.entity.User;
import com.dat.backend.authservice.listener.ProducerListener;
import com.dat.backend.authservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {
    @Value("${keycloak.token-uri}")
    private String tokenUrl;
    @Value("${keycloak.client-id}")
    private String clientId;
    @Value("${keycloak.client-secret}")
    private String clientSecret;
    @Value("${keycloak.create-user-uri}")
    private String createUserUri;
    @Value("${keycloak.client-uuid-uri}")
    private String clientUuidUri;

    private final ThreadPoolTaskExecutor executor;
    private final UserRepository userRepository;
    private final KafkaTemplate<String, com.dat.shared.auth.RegisterResponse> kafkaTemplate;
    private final ProducerListener producerListener;

    private final RestClient restClient = RestClient.create();

    public LoginResponse login(AuthRequest authRequest) {
        String username = authRequest.getUsername();
        String password = authRequest.getPassword();


        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "password");
        formData.add("client_id", clientId);
        formData.add("client_secret", clientSecret);
        formData.add("username", username);
        formData.add("password", password);
        // System.out.println(formData);
        Map response = restClient.post()
                .uri(tokenUrl)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(formData)
                .retrieve()
                .body(Map.class);

        if (response == null || !response.containsKey("access_token")) {
            throw new RuntimeException("No response from Keycloak or invalid credentials");
        }

        return LoginResponse.builder()
                .accessToken(response.get("access_token").toString())
                .refreshToken(response.get("refresh_token").toString())
                .build();
    }

    public RegisterResponse register(AuthRequest authRequest) {

        String username = authRequest.getUsername();
        String password = authRequest.getPassword();

        // TODO: Get access token for admin user to create new users
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("grant_type", "client_credentials");
        formData.add("client_id", clientId);
        formData.add("client_secret", clientSecret);
        // System.out.println(formData);
        Map response = restClient.post()
                .uri(tokenUrl)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(formData)
                .retrieve()
                .body(Map.class);
        if (response == null || !response.containsKey("access_token")) {
            throw new RuntimeException("Failed to get admin access token");
        }
        String adminAccessToken = (String) response.get("access_token");
        // TODO: create user in Keycloak via Admin REST API
        Map<String, Object> userPayload = Map.of(
                "username", username,
                "enabled", true,
                "credentials", List.of(Map.of(
                        "type", "password",
                        "value", password,
                        "temporary", false
                ))
        );
        ResponseEntity<Void> createUserResponse = restClient.post()
                .uri(createUserUri)
                .header("Authorization", "Bearer " + adminAccessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(userPayload)
                .retrieve()
                .toBodilessEntity();

        if (createUserResponse.getStatusCode() != HttpStatus.CREATED) {
            throw new RuntimeException("Failed to create user in Keycloak");
        }

        // TODO: Get client UUID from Keycloak
        List clientResponse = restClient.get()
                .uri(clientUuidUri + "?clientId=" + clientId + "&exact=true")
                .header("Authorization", "Bearer " + adminAccessToken)
                .retrieve()
                .body(List.class);
        if (clientResponse == null || clientResponse.isEmpty()) {
            throw new RuntimeException("Failed to get client UUID from Keycloak");
        }
        Map<String, Object> clientResponseMap = (Map<String, Object>) clientResponse.get(0);
        if (!clientResponseMap.containsKey("id")) {
            throw new RuntimeException("Failed to get client UUID from Keycloak");
        }
        String clientUuid = (String) clientResponseMap.get("id");
        // System.out.println("Client UUID: " + clientUuid);

        // TODO: get Role payload
        String roleInfoUri = clientUuidUri + "/" + clientUuid + "/roles/user"; // hardcode role "user"
        Map roleResponse = restClient.get()
                .uri(roleInfoUri)
                .header("Authorization", "Bearer " + adminAccessToken)
                .retrieve()
                .body(Map.class);
        if (roleResponse == null || !roleResponse.containsKey("name")) {
            throw new RuntimeException("Failed to get role info from Keycloak");
        }

        // Wrap role info in a list
        List<Map<String, Object>> rolesPayload = List.of(roleResponse);

        // TODO : get user id from Keycloak
        String getUserIdUri = createUserUri + "?username=" + username + "&exact=true";
        List users = restClient.get()
                .uri(getUserIdUri)
                .header("Authorization", "Bearer " + adminAccessToken)
                .retrieve()
                .body(List.class);
        if (users == null || users.isEmpty()) {
            throw new RuntimeException("Failed to get user ID from Keycloak");
        }
        Map firstUser = (Map) users.get(0);
        if (!firstUser.containsKey("id")) {
            throw new RuntimeException("Failed to get user ID from Keycloak");
        }
        String userId = (String) firstUser.get("id");
        // System.out.println("User ID: " + userId);

        // TODO: attach role to user via Admin REST API
        String assignRoleUri = createUserUri + "/" + userId + "/role-mappings/clients/" + clientUuid;
        ResponseEntity<Void> assignRoleResponse = restClient.post()
                .uri(assignRoleUri)
                .header("Authorization", "Bearer " + adminAccessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(rolesPayload)
                .retrieve()
                .toBodilessEntity();

        if (assignRoleResponse.getStatusCode() != HttpStatus.NO_CONTENT) {
            throw new RuntimeException("Failed to assign role to user in Keycloak");
        }

        // TODO: save user to local database
        User newUser = User.builder()
                .username(username)
                .id(userId)
                .role("user")
                .build();
        userRepository.save(newUser);
        // System.out.println("User " + username + " created successfully in Keycloak with role 'user'");

        // TODO: send user data to Kafka topic "register-topic"

        com.dat.shared.auth.RegisterResponse arvoResponse = com.dat.shared.auth.RegisterResponse.newBuilder()
                .setUserId(userId)
                .setUsername(username)
                .setRole("user")
                .build();

        executor.execute(() -> {
            sendToKafka(arvoResponse);
        });

        return RegisterResponse.builder()
                .userId(userId)
                .username(username)
                .role("user")
                .build();
    }

    private void sendToKafka(com.dat.shared.auth.RegisterResponse arvoResponse) {
        long startTime = System.currentTimeMillis();
        ProducerRecord<String, com.dat.shared.auth.RegisterResponse> record = new ProducerRecord<>("register-topic", arvoResponse.getUserId().toString(), arvoResponse);
        CompletableFuture<SendResult<String, com.dat.shared.auth.RegisterResponse>> res = kafkaTemplate.send(record);
        res.whenComplete((response, ex) -> {
            if (ex != null) {
                producerListener.onError(arvoResponse.getUserId().toString(), record.value(), new Exception(ex));
            } else {
                long duration = System.currentTimeMillis() - startTime;
                producerListener.onSuccess(arvoResponse.getUserId().toString(), record.value(), duration);
            }
        });
    }
}
