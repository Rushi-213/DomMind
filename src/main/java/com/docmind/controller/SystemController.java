package com.docmind.controller;

import com.docmind.dto.SystemDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/")
public class SystemController {

    @GetMapping("health")
    public ResponseEntity<SystemDto> health() {
        return ResponseEntity.status(HttpStatus.OK).body(new SystemDto(true, "DocMind Backend is up and running"));
    }
}