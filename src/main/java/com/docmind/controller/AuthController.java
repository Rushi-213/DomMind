package com.docmind.controller;

import com.docmind.dto.LoginRequest;
import com.docmind.dto.LoginResponse;
import com.docmind.dto.RegisterUserRequest;
import com.docmind.dto.UserDto;
import com.docmind.entity.User;
import com.docmind.exception.ResourceNotFoundException;
import com.docmind.repository.UserRepository;
import com.docmind.security.CustomUserDetails;
import com.docmind.service.JwtService;
import com.docmind.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Endpoints for user registration and JWT login")
public class AuthController {

    private final UserService userService;
    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final JwtService jwtService;

    @PostMapping("/register")
    @Operation(summary = "Register a new user account")
    public ResponseEntity<UserDto> register(@Valid @RequestBody RegisterUserRequest request) {
        UserDto userDto = userService.registerUser(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(userDto);
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user and generate JWT access token")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password())
        );

        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String accessToken = jwtService.generateToken(new CustomUserDetails(user));
        UserDto userDto = new UserDto(user.getId(), user.getUsername(), user.getEmail(), user.getRole());

        return ResponseEntity.ok(new LoginResponse(accessToken, userDto));
    }
}
