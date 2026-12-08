package com.sentinel.backend.web;

import com.sentinel.backend.config.AuthUser;
import com.sentinel.backend.service.PhotoService;
import com.sentinel.backend.web.Dtos.PhotoDto;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

/** Photo evidence: upload (multipart "file"), list, and view. */
@RestController
@RequestMapping("/api")
public class PhotoController {
    private final PhotoService photos;

    public PhotoController(PhotoService photos) { this.photos = photos; }

    @PostMapping(value = "/reports/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PhotoDto addToReport(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                @RequestParam("file") MultipartFile file,
                                @RequestParam(value = "caption", required = false) String caption) {
        return photos.addToReport(me, id, file, caption);
    }

    @PostMapping(value = "/cases/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PhotoDto addToCase(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                              @RequestParam("file") MultipartFile file,
                              @RequestParam(value = "caption", required = false) String caption) {
        return photos.addToCase(me, id, file, caption);
    }

    @GetMapping("/reports/{id}/photos")
    public List<PhotoDto> reportPhotos(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return photos.forReport(me, id);
    }

    @GetMapping("/cases/{id}/photos")
    public List<PhotoDto> casePhotos(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return photos.forCase(me, id);
    }

    @GetMapping("/photos/{id}")
    public ResponseEntity<byte[]> image(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        PhotoService.Image img = photos.image(me, id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(img.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePrivate())
                .body(img.data());
    }
}
