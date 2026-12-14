package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.PrivateImageService;
import java.security.Principal;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Controller
@RequestMapping("/events/{event}/files")
public class PrivateImageController {
    private final Access access;
    private final Store db;
    private final PrivateImageService images;
    public PrivateImageController(Access access,Store db,PrivateImageService images){this.access=access;this.db=db;this.images=images;}
    @GetMapping("/{kind}/{target}")
    public String index(@PathVariable long event,@PathVariable String kind,@PathVariable long target,Principal p,Model m) {
        m.addAttribute("images",images.list(event,access.id(p),kind,target));
        m.addAttribute("event",db.one("SELECT id,name,status FROM wedding WHERE id=?",event));
        m.addAttribute("acceptsImages", images.acceptsImages(event,access.id(p),kind,target));
        m.addAttribute("kind",kind); m.addAttribute("target",target);
        return "event/files";
    }
    @PostMapping("/{kind}/{target}")
    public String upload(@PathVariable long event,@PathVariable String kind,@PathVariable long target,Principal p,
                         @RequestParam String caption,@RequestParam MultipartFile file,@RequestParam(required=false) String redactions) throws IOException {
        images.upload(event,access.id(p),kind,target,caption,file,redactions);
        return "redirect:/events/"+event+"/files/"+kind+"/"+target;
    }
    @PostMapping("/{kind}/{target}/remove")
    public String remove(@PathVariable long event,@PathVariable String kind,@PathVariable long target,@RequestParam UUID id,Principal p) {
        images.remove(event,access.id(p),kind,target,id);
        return "redirect:/events/"+event+"/files/"+kind+"/"+target;
    }
    @GetMapping("/image/{id}")
    public ResponseEntity<byte[]> file(@PathVariable long event,@PathVariable UUID id,Principal p) {
        var image=images.download(event,access.id(p),id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options","nosniff")
            .contentType(MediaType.parseMediaType((String)image.get("media_type"))).body((byte[])image.get("content"));
    }
}
