package com.assignment.chamnongdai.service;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/** Event deadlines are civil dates in the ceremony's supported time zone. */
public record TaskCalendar(String period,LocalDate date,String state,boolean overdueOnly,LocalDate previous,LocalDate next,
                           Map<LocalDate,List<Map<String,Object>>> days,long total,long done,long overdue) {
    public static TaskCalendar build(List<Map<String,Object>> tasks,String period,LocalDate date,String state,boolean overdueOnly) {
        Rules.choice(period,"DAY","WEEK","MONTH");
        Rules.choice(state,"ALL","TO_DO","IN_PROGRESS","BLOCKED","DONE");
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Phnom_Penh"));
        if(date==null)date=today;
        LocalDate start=switch(period){
            case "MONTH" -> date.withDayOfMonth(1);
            case "WEEK" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            default -> date;
        };
        Period width=switch(period){case "MONTH" -> Period.ofMonths(1); case "WEEK" -> Period.ofWeeks(1); default -> Period.ofDays(1);};
        var days=new LinkedHashMap<LocalDate,List<Map<String,Object>>>();
        start.datesUntil(start.plus(width)).forEach(d->days.put(d,new ArrayList<>()));
        long done=0,overdue=0;
        for(var task:tasks){
            boolean finished="DONE".equals(task.get("status"));
            if(finished)done++;
            LocalDate due=((java.sql.Date)task.get("due_date")).toLocalDate();
            boolean late=!finished && due.isBefore(today);
            if(late)overdue++;
            if(days.containsKey(due) && ("ALL".equals(state)||state.equals(task.get("status"))) && (!overdueOnly||late))days.get(due).add(task);
        }
        return new TaskCalendar(period,date,state,overdueOnly,start.minus(width),start.plus(width),days,tasks.size(),done,overdue);
    }
}
