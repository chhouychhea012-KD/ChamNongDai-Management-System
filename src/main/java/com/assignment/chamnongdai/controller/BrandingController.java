package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.PlatformService;
import java.io.IOException;
import java.security.Principal;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Controller
public class BrandingController {
    private final PlatformService platform;
    private final Access access;

    public BrandingController(PlatformService platform, Access access) {
        this.platform = platform;
        this.access = access;
    }

    @GetMapping("/images/platform-logo")
    public ResponseEntity<byte[]> logo() {
        return platform.publishedLogo().map(row -> ResponseEntity.ok().cacheControl(CacheControl.noCache())
                .contentType(MediaType.parseMediaType((String) row.get("content_type")))
                .body((byte[]) row.get("content"))).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/admin/settings/logo")
    public String upload(@RequestParam MultipartFile file, Principal principal) throws IOException {
        platform.publishLogo(access.id(principal), file);
        return "redirect:/admin/settings";
    }

    @PostMapping("/admin/settings/logo/reset")
    public String reset(@RequestParam(defaultValue="false") boolean confirmed, Principal principal) {
        platform.resetLogo(access.id(principal), confirmed);
        return "redirect:/admin/settings";
    }
}
