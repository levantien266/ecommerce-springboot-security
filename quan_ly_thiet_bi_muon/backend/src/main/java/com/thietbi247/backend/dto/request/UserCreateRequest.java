package com.thietbi247.backend.dto.request;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UserCreateRequest {
    @NotBlank(message = "INVALID_REQUEST")
    String userName;
    @Email(message = "INVALID_REQUEST")
    String email;

    @Size(min = 8, message = "PASSWORD_TOO_SHORT")
    String password;
    String phone;
    String address;
    Integer room;
    List<String> roles;
}