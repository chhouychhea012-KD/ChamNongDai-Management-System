package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.EventDecisionPolicy;
import java.security.Principal;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}/approvals/policies")
public class DecisionPolicyController {
    private final EventDecisionPolicy policies;private final Access access;
    public DecisionPolicyController(EventDecisionPolicy policies,Access access){this.policies=policies;this.access=access;}
    @GetMapping public String page(@PathVariable long event,Principal principal,Model model){
        model.addAllAttributes(policies.page(event,access.id(principal)));return "event/decision-policies";
    }
    @PostMapping public String save(@PathVariable long event,Principal principal,@RequestParam String kind,
                                     @RequestParam String mode,@RequestParam(defaultValue="") String reviewers){
        if(reviewers.length()>250)throw new IllegalArgumentException("Choose different eligible reviewers in the intended order.");
        var ids=reviewers.isBlank()?List.<Long>of():Arrays.stream(reviewers.split(",",-1)).map(String::strip).map(Long::valueOf).toList();
        policies.configure(event,access.id(principal),kind,mode,ids);return "redirect:/events/"+event+"/approvals/policies";
    }
}
