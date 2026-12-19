package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.MemoryService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.UUID;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/events/{event}/memories")
public class MemoryController {
    private final Access access;
    private final Store db;
    private final MemoryService memories;
    public MemoryController(Access access, Store db, MemoryService memories) {
        this.access = access; this.db = db; this.memories = memories;
    }
    @ModelAttribute
    public void owner(@PathVariable long event, Principal principal) {
        access.require(event, access.id(principal), "OWNER");
    }

    @ExceptionHandler(java.io.FileNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String missingFile() { return "error/404"; }

    private String page(long event, long actor, int page, Model model) {
        var rows = memories.list(event, actor, page);
        model.addAttribute("memories", rows.stream().limit(24).toList());
        model.addAttribute("hasNext", rows.size() > 24);
        model.addAttribute("page", page);
        model.addAttribute("event", db.one("SELECT id,name,status FROM wedding WHERE id=?", event));
        model.addAttribute("memoryLimitMb", memories.fileLimit() / (1024 * 1024));
        return "event/memories";
    }

    @GetMapping
    public String index(@PathVariable long event, @RequestParam(defaultValue="1") int page, Principal principal, Model model) {
        return page(event, access.id(principal), page, model);
    }

    @PostMapping
    public String upload(@PathVariable long event, @RequestParam String caption, @RequestParam MultipartFile file,
                         Principal principal, Model model, HttpServletResponse response, RedirectAttributes flash) {
        long actor = access.id(principal);
        try {
            memories.upload(event, actor, caption, file);
            flash.addFlashAttribute("success", "Memory uploaded. Only the event owner can access it.");
            return "redirect:/events/" + event + "/memories";
        } catch (IllegalArgumentException failure) {
            response.setStatus(400);
            model.addAttribute("error", failure.getMessage());
            model.addAttribute("formCaption", caption);
            return page(event, actor, 1, model);
        } catch (IOException failure) {
            response.setStatus(503);
            model.addAttribute("error", "Private memory storage is unavailable. Try again or contact support.");
            model.addAttribute("formCaption", caption);
            return page(event, actor, 1, model);
        }
    }

    @PostMapping("/{id}/caption")
    public String caption(@PathVariable long event, @PathVariable UUID id, @RequestParam int version,
                          @RequestParam String caption, Principal principal, RedirectAttributes flash) {
        memories.rename(event, access.id(principal), id, version, caption);
        flash.addFlashAttribute("success", "Memory caption updated.");
        return "redirect:/events/" + event + "/memories";
    }

    @PostMapping("/{id}/remove")
    public String remove(@PathVariable long event, @PathVariable UUID id, @RequestParam int version,
                         Principal principal, RedirectAttributes flash) {
        memories.remove(event, access.id(principal), id, version);
        flash.addFlashAttribute("success", "Memory removed.");
        return "redirect:/events/" + event + "/memories";
    }

    @GetMapping("/{id}/media")
    public ResponseEntity<Resource> media(@PathVariable long event, @PathVariable UUID id,
            @RequestParam(defaultValue="false") boolean download, Principal principal) throws IOException {
        var file = memories.media(event, access.id(principal), id);
        var disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
            .filename(file.filename(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .header("X-Content-Type-Options", "nosniff")
            .header("Content-Disposition", disposition.toString())
            .contentType(MediaType.parseMediaType(file.type())).body(file.resource());
    }
}
