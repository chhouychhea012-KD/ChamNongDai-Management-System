package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.PlanningService;
import com.assignment.chamnongdai.service.PlanningReviews;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}")
public class PlanningController {
    private final Access access;
    private final PlanningService planning;
    private final PlanningReviews reviews;
    public PlanningController(Access access,PlanningService planning,PlanningReviews reviews){this.access=access;this.planning=planning;this.reviews=reviews;}

    @GetMapping("/planning")
    public String finances(@PathVariable long event,Principal p,Model m) {
        long actor=access.id(p);
        m.addAllAttributes(planning.finances(event,actor));
        m.addAttribute("role",access.eventRole(event,actor));
        return "event/planning";
    }
    @GetMapping("/tasks")
    @SuppressWarnings("unchecked")
    public String tasks(@PathVariable long event,@RequestParam(defaultValue="WEEK") String period,
                        @RequestParam(required=false) java.time.LocalDate date,@RequestParam(defaultValue="ALL") String state,
                        @RequestParam(defaultValue="false") boolean overdueOnly,Principal p,Model m){
        var board=planning.taskBoard(event,access.id(p));
        m.addAllAttributes(board);
        m.addAttribute("calendar",com.assignment.chamnongdai.service.TaskCalendar.build(
            (java.util.List<java.util.Map<String,Object>>)board.get("tasks"),period,date,state,overdueOnly));
        return "event/tasks";
    }
    @PostMapping("/tasks/milestones/{id}/schedule")
    public String schedule(@PathVariable long event,@PathVariable long id,@RequestParam(required=false) java.time.LocalDate start,
                           @RequestParam(required=false) Long prerequisite,Principal p){
        planning.scheduleMilestone(event,access.id(p),id,start,prerequisite);
        return "redirect:/events/"+event+"/tasks";
    }
    @PostMapping("/tasks/milestones/{id}/complete")
    public String milestoneDone(@PathVariable long event,@PathVariable long id,@RequestParam boolean complete,Principal p){
        planning.finishMilestone(event,access.id(p),id,complete);
        return "redirect:/events/"+event+"/tasks";
    }
    
    @PostMapping("/planning/vendors")
    public String vendor(@PathVariable long event,@ModelAttribute PlanningService.Vendor form,Principal p) {
        planning.vendor(event,access.id(p),form);
        return "redirect:/events/"+event+"/planning";
    }

    @PostMapping("/planning/category")
    public String category(@PathVariable long event,@RequestParam String name,Principal p) {
        planning.categorySetting(event,access.id(p),name); return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/policy")
    public String policy(@PathVariable long event,@RequestParam(defaultValue="false") boolean block,Principal p) {
        planning.budgetPolicy(event,access.id(p),block); return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/vendors/reuse")
    public String reuse(@PathVariable long event,@RequestParam long vendor,Principal p) {
        planning.reuseVendor(event,access.id(p),vendor); return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/quotes/{quote}/expense")
    public String contractExpense(@PathVariable long event,@PathVariable long quote,@RequestParam(required=false) java.time.LocalDate due,Principal p){
        planning.contractExpense(event,access.id(p),quote,due);return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/quotes/{quote}/contract")
    public String contract(@PathVariable long event,@PathVariable long quote,@RequestParam java.time.LocalDate signed,
                           @RequestParam String deposit,Principal p) {
        planning.contract(event,access.id(p),quote,signed,deposit); return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/quotes/{quote}/deliverables")
    public String deliverable(@PathVariable long event,@PathVariable long quote,@RequestParam(required=false) Long id,
            @RequestParam(required=false) String description,@RequestParam(required=false) java.time.LocalDate due,
            @RequestParam(required=false) String evidence,Principal p) {
        planning.deliverable(event,access.id(p),quote,id,description,due,evidence); return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/budgets")
    public String budget(@PathVariable long event,@ModelAttribute PlanningService.Allocation form,Principal p) {
        planning.budget(event,access.id(p),form);
        return "redirect:/events/"+event+"/planning";
    }

    @PostMapping("/planning/expenses")
    public String expense(@PathVariable long event,@ModelAttribute PlanningService.Expense form,Principal p) {
        planning.expense(event,access.id(p),form);
        return "redirect:/events/"+event+"/planning";
    }

    @GetMapping("/planning/budget-workbook")
    public void budgets(@PathVariable long event,Principal p,jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        var bytes=planning.budgetWorkbook(event,access.id(p));
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition","attachment; filename=budget-and-expenses.xlsx");
        response.getOutputStream().write(bytes);
    }
    @GetMapping("/planning/expenses")
    public String expenseSearch(@PathVariable long event,@RequestParam(defaultValue="ALL") String status,
             @RequestParam(defaultValue="ALL") String category,@RequestParam(required=false) Long vendor,@RequestParam(required=false) java.time.LocalDate start,
             @RequestParam(required=false) java.time.LocalDate end,Principal p,Model m){
        m.addAttribute("eid",event);m.addAttribute("result",planning.expenseReport(event,access.id(p),status,category,vendor,start,end));
        m.addAttribute("filter",new com.assignment.chamnongdai.service.ExportAudit.Expenses(status,category,vendor,start,end));
        return "event/expense-search";
    }
    @GetMapping("/planning/export")
    public void export(@PathVariable long event,@RequestParam(defaultValue="ALL") String status,
                       @RequestParam(defaultValue="ALL") String category,@RequestParam(required=false) Long vendor,
                       @RequestParam(required=false) java.time.LocalDate start,@RequestParam(required=false) java.time.LocalDate end,
                       Principal p,jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        var bytes=planning.expenseWorkbook(event,access.id(p),status,category,vendor,start,end);
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition","attachment; filename=event-expenses.xlsx");
        response.getOutputStream().write(bytes);
    }
    @PostMapping("/planning/expenses/state")
    public String state(@PathVariable long event,@RequestParam long expense,@RequestParam String next,Principal p) {
        planning.expenseState(event,access.id(p),expense,next);
        return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/returns")
    public String returned(@PathVariable long event,@RequestParam long expense,@RequestParam String amount,@RequestParam String reference,
                           @RequestParam String reason,Principal p) {
        planning.returned(event,access.id(p),expense,amount,reference,reason);
        return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/payments")
    public String payment(@PathVariable long event,@ModelAttribute PlanningService.Payment form,Principal p) {
        planning.pay(event,access.id(p),form);
        return "redirect:/events/"+event+"/planning";
    }

    @PostMapping("/tasks")
    public String task(@PathVariable long event,@ModelAttribute PlanningService.Task form,Principal p) {
        planning.task(event,access.id(p),form);
        return "redirect:/events/"+event+"/tasks";
    }
    @PostMapping("/planning/quotes")
    public String quote(@PathVariable long event,@ModelAttribute PlanningService.Quote form,Principal p) {
        planning.quote(event,access.id(p),form);
        return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/quotes/select")
    public String select(@PathVariable long event,@RequestParam long quote,@RequestParam String reason,@RequestParam(required=false) String contract,Principal p) {
        planning.selectQuote(event,access.id(p),quote,reason,contract);
        return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/quotes/accept")
    public String accept(@PathVariable long event,@RequestParam long quote,@RequestParam String evidence,Principal p) {
        planning.acceptDelivery(event,access.id(p),quote,evidence);
        return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/tasks/milestones")
    public String milestone(@PathVariable long event,@RequestParam String name,@RequestParam java.time.LocalDate due,@RequestParam long owner,Principal p) {
        planning.milestone(event,access.id(p),name,due,owner);
        return "redirect:/events/"+event+"/tasks";
    }
    @PostMapping("/tasks/comment")
    public String comment(@PathVariable long event,@RequestParam long task,@RequestParam String body,Principal p) {
        planning.comment(event,access.id(p),task,body);
        return "redirect:/events/"+event+"/tasks";
    }
    @PostMapping("/planning/review")
    public String review(@PathVariable long event,@RequestParam String type,@RequestParam long id,@RequestParam boolean approve,
                         @RequestParam(required=false) String note,Principal p) {
        planning.review(event,access.id(p),type,id,approve,note);
        return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/review-policy")
    public String reviewPolicy(@PathVariable long event,@RequestParam String mode,
            @RequestParam(required=false) java.util.List<Long> reviewer,@RequestParam java.util.Map<String,String> fields, Principal principal) {
        var ordered = reviewer == null ? java.util.List.<Long>of() : reviewer.stream().filter(java.util.Objects::nonNull).toList();
        if ("SEQUENTIAL".equals(mode) && ordered.stream().anyMatch(id -> fields.containsKey("order_"+id))) {
            var positions = new java.util.TreeMap<Integer,Long>();
            for (long id : ordered) {
                int position;
                try { position = Integer.parseInt(fields.get("order_"+id)); }
                catch (NumberFormatException ex) { throw new IllegalArgumentException("Choose a distinct positive position for every selected reviewer."); }
                if (position<1 || positions.put(position,id)!=null)
                    throw new IllegalArgumentException("Choose a distinct positive position for every selected reviewer.");
            }
            ordered = java.util.List.copyOf(positions.values());
        }
        reviews.configure(event,access.id(principal),mode,ordered);
        return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/planning/review-withdrawal")
    public String withdrawReview(@PathVariable long event,@RequestParam String type,@RequestParam long id,
            @RequestParam String reason,Principal principal) {
        reviews.withdraw(event,access.id(principal),type,id,reason);
        return "redirect:/events/"+event+"/planning";
    }
    @PostMapping("/tasks/{task}/edit")
    public String editTask(@PathVariable long event,@PathVariable long task,@ModelAttribute PlanningService.Task form,Principal p) {
        planning.saveTask(event,access.id(p),task,form);
        return "redirect:/events/"+event+"/tasks";
    }
    @PostMapping("/tasks/{task}/archive")
    public String archiveTask(@PathVariable long event,@PathVariable long task,Principal p) {
        planning.archiveTask(event,access.id(p),task);
        return "redirect:/events/"+event+"/tasks";
    }
    @PostMapping("/tasks/{task}/checklist")
    public String checklist(@PathVariable long event,@PathVariable long task,@RequestParam(required=false) Long item,
                            @RequestParam(defaultValue="") String label,@RequestParam(defaultValue="false") boolean done,Principal p) {
        planning.checklist(event,access.id(p),task,item,label,done);
        return "redirect:/events/"+event+"/tasks";
    }
    @PostMapping("/tasks/milestones/{id}")
    public String editMilestone(@PathVariable long event,@PathVariable long id,@RequestParam String name,
            @RequestParam java.time.LocalDate due,@RequestParam long owner,@RequestParam(defaultValue="false") boolean archive,Principal p) {
        planning.reviseMilestone(event,access.id(p),id,name,due,owner,archive);
        return "redirect:/events/"+event+"/tasks";
    }
    @PostMapping("/tasks/status")
    public String status(@PathVariable long event,@RequestParam long task,@RequestParam String status,Principal p) {
        planning.taskStatus(event,access.id(p),task,status);
        return "redirect:/events/"+event+"/tasks";
    }
}
