package com.beelive.rag_eval.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class IngestionPageController {

    @GetMapping({"/", "/documents/upload"})
    public String uploadPage() {
        return "document-upload";
    }

    @GetMapping("/chat")
    public String chatPage() {
        return "chat";
    }
}
