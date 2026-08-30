package com.beelive.rag_eval.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class AppHealthCheckController {

    @GetMapping
    public ResponseEntity<String> getApplicationHealthCheck() {
        return ResponseEntity.status(HttpStatus.OK).body("Application is healthy");
    }

}
