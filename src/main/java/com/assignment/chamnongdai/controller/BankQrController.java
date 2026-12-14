package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.*;
import java.io.IOException;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class BankQrController{
    private final BankQrService qr;private final InvitationService invitations;private final Access access;
    public BankQrController(BankQrService qr,InvitationService invitations,Access access){this.qr=qr;this.invitations=invitations;this.access=access;}
    @GetMapping("/events/{event}/bank/qr")
    public String page(@PathVariable long event,Principal p,Model m){m.addAllAttributes(qr.page(event,access.id(p)));m.addAttribute("eid",event);return "event/bank-qr";}
    @PostMapping("/events/{event}/bank/qr") public String upload(@PathVariable long event,@RequestParam long account,@RequestParam MultipartFile file,Principal p) throws IOException{
        qr.upload(event,access.id(p),account,file);return "redirect:/events/"+event+"/bank/qr";
    }
    @PostMapping("/events/{event}/bank/qr/{id}/review") public String review(@PathVariable long event,@PathVariable UUID id,@RequestParam boolean approve,
                @RequestParam(defaultValue="") String identifier,@RequestParam String reason,Principal p){
        qr.review(event,access.id(p),id,approve,identifier,reason);return "redirect:/events/"+event+"/bank/qr";
    }
    @PostMapping("/events/{event}/bank/qr/{id}/publish") public String publish(@PathVariable long event,@PathVariable UUID id,@RequestParam(defaultValue="false") boolean consent,Principal p){
        qr.publish(event,access.id(p),id,consent);return "redirect:/events/"+event+"/bank/qr";
    }
    @PostMapping("/events/{event}/bank/qr/withdraw") public String withdraw(@PathVariable long event,Principal p){qr.withdraw(event,access.id(p));return "redirect:/events/"+event+"/bank/qr";}
    private ResponseEntity<byte[]> response(BankQrService.Image image){return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
            .header("Referrer-Policy","no-referrer").header("X-Content-Type-Options","nosniff").contentType(MediaType.parseMediaType(image.type())).body(image.bytes());}
    @GetMapping("/events/{event}/bank/qr/{id}/image") public ResponseEntity<byte[]> image(@PathVariable long event,@PathVariable UUID id,Principal p){return response(qr.image(event,access.id(p),id));}
    @GetMapping("/invite/{token}/payment-qr") public ResponseEntity<byte[]> guest(@PathVariable String token){
        var invite=invitations.visit(token);
        try{return response(qr.published((Long)invite.get("event_id"),(Integer)invite.get("page_version")));}
        catch(IllegalArgumentException absent){throw new ResponseStatusException(HttpStatus.NOT_FOUND);}
    }
}
