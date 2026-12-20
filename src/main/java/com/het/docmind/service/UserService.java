package com.het.docmind.service;

import com.het.docmind.dto.RegisterUserRequest;
import com.het.docmind.dto.UserDto;
import com.het.docmind.entity.Role;
import com.het.docmind.entity.User;
import com.het.docmind.repository.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserDto registerUser(@Valid RegisterUserRequest registerUserRequest) {

        // Validate username
        if(registerUserRequest.username().isBlank()){
            throw new IllegalArgumentException("Username cannot be blank");
        }
        if(userRepository.existsByUsername(registerUserRequest.username())){
            throw new IllegalArgumentException("Username already exists");
        }

        User user = User.builder()
                .username(registerUserRequest.username())
                .email(registerUserRequest.email())
                .password(passwordEncoder.encode(registerUserRequest.password())    )
                .role(Role.USER)
                .build();

        User savedUser = userRepository.save(user);

        return new UserDto(
                savedUser.getId(),
                savedUser.getUsername(),
                savedUser.getEmail(),
                savedUser.getRole()
        );

    }
}
