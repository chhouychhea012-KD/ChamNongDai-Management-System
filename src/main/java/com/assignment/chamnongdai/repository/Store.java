package com.assignment.chamnongdai.repository;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
@Repository
public class Store {
    private final JdbcTemplate jdbc;
    public Store(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public List<Map<String,Object>> rows(String sql, Object... args) { return jdbc.queryForList(sql,args); }
    public Map<String,Object> one(String sql,Object... args) { var list=rows(sql,args); if(list.isEmpty()) throw new IllegalArgumentException("Record not found"); return list.getFirst(); }
    public int update(String sql,Object... args) { return jdbc.update(sql,args); }
    public long insert(String sql,Object... args) { return jdbc.queryForObject(sql+" RETURNING id",Long.class,args); }
    public boolean exists(String sql,Object... args) { return !rows(sql,args).isEmpty(); }
}
