package com.docmind.service;

import com.docmind.dto.RegisterUserRequest;
import com.docmind.dto.UserDto;
import com.docmind.entity.Role;
import com.docmind.entity.User;
import com.docmind.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserDto registerUser(RegisterUserRequest request) {
        if (request.username() == null || request.username().isBlank()) {
            throw new IllegalArgumentException("Username cannot be blank");
        }
        if (userRepository.existsByUsername(request.username().trim())) {
            throw new IllegalArgumentException("Username already exists");
        }
        if (userRepository.existsByEmail(request.email().trim())) {
            throw new IllegalArgumentException("Email already exists");
        }

        User user = User.builder()
                .username(request.username().trim())
                .email(request.email().trim())
                .password(passwordEncoder.encode(request.password()))
                .role(Role.USER)
                .build();

        User saved = userRepository.save(user);
        return new UserDto(saved.getId(), saved.getUsername(), saved.getEmail(), saved.getRole());
    }
}
