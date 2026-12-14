package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.service.ItemInventoryService;
import com.assignment.chamnongdai.service.ItemCustodyService;
import com.assignment.chamnongdai.security.Access;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}/items")
public class ItemController {
    private final Access access;
    private final ItemInventoryService inventory;
    private final ItemCustodyService custody;
    public ItemController(Access access,ItemInventoryService inventory,ItemCustodyService custody){this.custody=custody;this.access=access;this.inventory=inventory;}
    @GetMapping
    public String items(@PathVariable long event,Principal p,@RequestParam(defaultValue="") String q,
                        @RequestParam(required=false) Long category,@RequestParam(required=false) String status,@RequestParam(defaultValue="1") int page,Model m) {
        if("CASHIER".equals(access.eventRole(event,access.id(p))))return "redirect:/events/"+event+"/items/custody";
        m.addAllAttributes(inventory.list(event,access.id(p),q,category,status,page));
        return "event/items";
    }
    @GetMapping("/custody")
    public String custody(@PathVariable long event,@RequestParam(defaultValue="1") int page,Principal p,Model model){
        model.addAllAttributes(custody.page(event,access.id(p),page));return "event/item-custody";
    }
    @PostMapping("/custody")
    public String request(@PathVariable long event,@ModelAttribute ItemCustodyService.Request request,Principal p){
        custody.request(event,access.id(p),request);return "redirect:/events/"+event+"/items/custody";
    }
    @PostMapping("/custody/{id}")
    public String decide(@PathVariable long event,@PathVariable long id,@RequestParam String outcome,
                         @RequestParam(defaultValue="") String reason,Principal p){
        custody.decide(event,access.id(p),id,outcome,reason);return "redirect:/events/"+event+"/items/custody";
    }
    @PostMapping("/categories")
    public String category(@PathVariable long event,@RequestParam(required=false) Long id,@RequestParam String name,
                           @RequestParam(defaultValue="true") boolean active,@RequestParam(required=false) String khmer,@RequestParam(required=false) String unit,Principal p) {
        inventory.category(event,access.id(p),id,name,active,khmer,unit);
        return "redirect:/events/"+event+"/items";
    }
    @PostMapping
    public String update(@PathVariable long event,@ModelAttribute ItemInventoryService.Update form,Principal p) {
        inventory.update(event,access.id(p),form);
        return "redirect:/events/"+event+"/items";
    }
}
