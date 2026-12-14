package coverage.fixture;

import com.assignment.chamnongdai.ChamNongDaiApplication;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.*;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import org.thymeleaf.IEngineConfiguration;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.templateresource.ITemplateResource;

/** Separate entry point on the test-only classpath. The packaged application never loads this configuration. */
@Configuration(proxyBeanMethods=false)
public class RenderCoverageMain implements WebMvcConfigurer {
    public static void main(String[] args){SpringApplication.run(new Class<?>[]{ChamNongDaiApplication.class,RenderCoverageMain.class,SimulatedServerFailure.class},args);}
    private static final String KEY=RenderCoverageMain.class.getName();
    private final Set<String> written=new HashSet<>();
    private final Path output=Path.of(Objects.requireNonNull(System.getenv("TEMPLATE_COVERAGE_OUTPUT")));

    @Bean(name="defaultTemplateResolver")
    SpringResourceTemplateResolver trackedTemplates(){
        var resolver=new SpringResourceTemplateResolver(){
            @Override protected ITemplateResource computeTemplateResource(IEngineConfiguration config,String owner,String name,String resourceName,String encoding,Map<String,Object> attrs){
                var original=super.computeTemplateResource(config,owner,name,resourceName,encoding,attrs);
                return new ITemplateResource(){
                    public String getDescription(){return original.getDescription();}
                    public String getBaseName(){return original.getBaseName();}
                    public boolean exists(){return original.exists();}
                    public ITemplateResource relative(String location){return original.relative(location);}
                    public Reader reader() throws IOException {
                        Reader reader=original.reader();
                        if(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request &&
                            request.getRequest().getAttribute(KEY) instanceof Render render && name.matches("[a-z0-9/_-]+"))render.templates.add(name);
                        return reader;
                    }
                };
            }
        };
        resolver.setPrefix("classpath:/templates/");resolver.setSuffix(".html");resolver.setCharacterEncoding("UTF-8");
        resolver.setCheckExistence(true);resolver.setCacheable(false);return resolver;
    }
    private static final class Render {
        final Set<String> templates=new LinkedHashSet<>();
        String view="",role="PUBLIC",state="—";
    }
    @Override public void addInterceptors(InterceptorRegistry registry){
        registry.addInterceptor(new HandlerInterceptor(){
            @Override public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler){
                Render render=new Render();
                var auth=SecurityContextHolder.getContext().getAuthentication();
                if(auth!=null && request.getUserPrincipal()!=null) render.role=auth.getAuthorities().stream().map(a->a.getAuthority()).filter(r->r.startsWith("ROLE_")).findFirst().orElse("ACCOUNT").replace("ROLE_","");
                request.setAttribute(KEY,render);return true;
            }
            @Override public void postHandle(HttpServletRequest request,HttpServletResponse response,Object handler,ModelAndView result){
                if(result==null || !(request.getAttribute(KEY) instanceof Render render))return;
                String view=result.getViewName();
                if(view!=null && view.matches("[a-z0-9/_-]+"))render.view=view;
                var model=result.getModel();
                if(model.get("eventRole") instanceof String role && role.matches("[A-Z_]+"))render.role=role;
                if(model.get("event") instanceof Map<?,?> event && event.get("status") instanceof String state && state.matches("[A-Z_]+"))render.state=state;
            }
            @Override public void afterCompletion(HttpServletRequest request,HttpServletResponse response,Object handler,Exception failure) throws IOException{
                if(failure!=null || !(request.getAttribute(KEY) instanceof Render render) || render.templates.isEmpty())return;
                // Only the Spring route pattern is retained. Raw URLs can contain live invitation/verification secrets.
                Object matched=request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                String route=matched==null?"(framework)":matched.toString();
                if(!route.matches("[a-zA-Z0-9/_*{}.:-]+"))route="(framework)";
                for(String template:render.templates){
                    String row=String.join("\t",template,render.view.isEmpty()?render.templates.iterator().next():render.view,request.getMethod(),route,
                        Integer.toString(response.getStatus()),render.role,render.state);
                    synchronized(written){if(written.add(row))Files.writeString(output,row+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
                }
            }
        });
    }
}
@RestController
class SimulatedServerFailure {
    @GetMapping("/__coverage__/server-error") void fail(){throw new IllegalStateException("Synthetic server-error rendering fixture");}
}
