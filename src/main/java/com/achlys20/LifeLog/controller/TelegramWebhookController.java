package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.service.NoteDetailService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class TelegramWebhookController {
    private final NoteDetailService noteDetailService;
}
