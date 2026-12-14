package com.assignment.chamnongdai.config;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.AccountService;
import org.springframework.boot.ApplicationRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
@Configuration
public class BootstrapAdmin {
    @Bean @Order(0) ApplicationRunner bootstrap(Store db,AccountService accounts,@Value("${app.bootstrap.email}") String email,@Value("${app.bootstrap.password}") String password){return args->{
        if(email.isBlank()&&password.isBlank())return;
        if(db.exists("SELECT id FROM app_user WHERE role='SUPER_ADMIN'")) return;
        if(email.isBlank()||password.isBlank())throw new IllegalArgumentException("Set both bootstrap credentials");
        accounts.create("Platform owner",email,password,"SUPER_ADMIN");
    };}
}
