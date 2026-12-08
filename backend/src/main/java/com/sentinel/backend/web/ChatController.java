package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.ChatModelService;
import com.sentinel.backend.service.ChatService;
import com.sentinel.backend.web.Dtos.ChatInfo;
import com.sentinel.backend.web.Dtos.ChatReply;
import com.sentinel.backend.web.Dtos.ChatRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** The support chat, for every signed-in role. */
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    private final ChatService chat;
    private final ChatModelService model;

    public ChatController(ChatService chat, ChatModelService model) {
        this.chat = chat;
        this.model = model;
    }

    @PostMapping
    public ChatReply ask(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ChatRequest req) {
        return chat.reply(me, req.message(), req.latitude(), req.longitude());
    }

    /** How the chat model was trained and how well it does on questions it never saw. */
    @GetMapping("/info")
    public ChatInfo info() { return model.info(); }
}
