package com.assignment.chamnongdai.service;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class AccountMail {
    private final Environment env;
    public AccountMail(Environment env) { this.env=env; }
    public boolean available() {
        return developmentMailbox()!=null || (!setting("SMTP_HOST").isBlank() && !setting("SMTP_FROM").isBlank()
            && setting("APP_PUBLIC_ORIGIN").matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?"));
    }
    private java.nio.file.Path developmentMailbox() {
        var profiles=java.util.List.of(env.getActiveProfiles());
        if(!profiles.contains("demo") || profiles.contains("prod") || !"127.0.0.1".equals(setting("server.address")) || setting("APP_DEV_MAIL_DIR").isBlank())
            return null;
        var path=java.nio.file.Path.of(setting("APP_DEV_MAIL_DIR")).normalize();
        if(!path.isAbsolute() || path.startsWith(java.nio.file.Path.of("").toAbsolutePath()) || !java.nio.file.Files.isDirectory(path))
            throw new IllegalArgumentException("Use an existing private demo mailbox directory outside the application directory.");
        return path;
    }
    private String setting(String key) { return env.getProperty(key,""); }
    public boolean localPreview() {return developmentMailbox()!=null;}
    static class BeforeDispatchFailure extends IllegalArgumentException {
        BeforeDispatchFailure() {super("Account email delivery is unavailable.");}
    }
    public void sendInboxNotice(String recipient,String locale) {
        sendInboxNotice(recipient,locale,java.util.UUID.randomUUID());
    }
    public void sendInboxNotice(String recipient,String locale,java.util.UUID deliveryKey) {
        boolean khmer="km".equals(locale);
        deliver(recipient,"NOTICE","/notifications",khmer?"ការជូនដំណឹង - ចំណងដៃ":"New ChamNongDai notification",
            khmer?"សូមចូលគណនីរបស់អ្នកដើម្បីមើលការជូនដំណឹង។":"Sign in to view your private notification.",deliveryKey);
    }
    public record InvitationCopy(String subject,String body){}
    public static InvitationCopy invitationCopy(boolean reminder) {
        return invitationCopy(reminder,"en");
    }
    public static InvitationCopy invitationCopy(boolean reminder,String language) {
        if ("km".equals(Rules.choice(language,"en","km")))
            return new InvitationCopy(reminder?"សូមឆ្លើយតបនឹងលិខិតអញ្ជើញរបស់អ្នក":"លិខិតអញ្ជើញផ្ទាល់ខ្លួនរបស់អ្នក",
                "ម្ចាស់ពិធីបានចែករំលែកលិខិតអញ្ជើញផ្ទាល់ខ្លួនជាមួយអ្នក។ សូមបើកតំណដើម្បីមើល និងឆ្លើយតប។");
        return new InvitationCopy(reminder?"Reminder to respond to your invitation":"Your personal ceremony invitation",
                "Your host has shared a private invitation with you. Open the link to view the invitation and RSVP.");
    }
    public void sendGuestInvitation(String recipient,String token,boolean reminder) {
        sendGuestInvitation(recipient,token,reminder,"en");
    }
    public void sendGuestInvitation(String recipient,String token,boolean reminder,String language) {
        if(!token.matches("[a-zA-Z0-9_-]{43}")) throw new IllegalArgumentException("Invalid invitation.");
        var copy=invitationCopy(reminder,language);
        deliver(recipient,reminder?"REMINDER":"INVITE","/invite/"+token,copy.subject(),copy.body());
    }
    public void send(String recipient,String purpose,String token) {
        send(recipient,purpose,token,"en");
    }
    public void send(String recipient,String purpose,String token,String language) {
        String path=(purpose.equals("VERIFY") || purpose.equals("EMAIL_CHANGE")) ? "/verify-email" : "/reset-password";
        String subject=switch(purpose) {
            case "VERIFY","EMAIL_CHANGE" -> "Verify your ChamNongDai email";
            case "SETUP" -> "Set up your ChamNongDai account";
            default -> "Reset your ChamNongDai password";
        };
        boolean khmer="km".equals(language);
        if (khmer) subject=switch(purpose) {
            case "VERIFY","EMAIL_CHANGE" -> "ផ្ទៀងផ្ទាត់អ៊ីមែលចំណងដៃរបស់អ្នក";
            case "SETUP" -> "រៀបចំគណនីចំណងដៃរបស់អ្នក";
            default -> "កំណត់ពាក្យសម្ងាត់ចំណងដៃថ្មី";
        };
        deliver(recipient,purpose,path+"?token="+token,subject,
            khmer?"សូមប្រើតំណនេះក្នុងរយៈពេល ៣០ នាទី ដើម្បីបន្ត។":"Use this link within 30 minutes to continue.");
    }
    private void deliver(String recipient,String purpose,String relative,String subject,String intro) {
        deliver(recipient,purpose,relative,subject,intro,null);
    }
    private void deliver(String recipient,String purpose,String relative,String subject,String intro,java.util.UUID deliveryKey) {
        if (!available()) throw new BeforeDispatchFailure();
        var mailbox=developmentMailbox();
        String origin=mailbox==null?setting("APP_PUBLIC_ORIGIN"):"http://127.0.0.1:"+env.getProperty("server.port",Integer.class,8090);
        String link=URI.create(origin).resolve(relative).toString();
        if(mailbox!=null) {
            try {
                String content="To: "+recipient+"\nPurpose: "+purpose+"\n"+subject+"\n"+intro+"\n"+link+"\n";
                if(deliveryKey==null)
                    java.nio.file.Files.writeString(mailbox.resolve(java.util.UUID.randomUUID()+".txt"),content,
                        StandardCharsets.UTF_8,java.nio.file.StandardOpenOption.CREATE_NEW);
                else publishLocalNotice(mailbox,deliveryKey,content);
            } catch(java.io.IOException | UnsupportedOperationException ex) {throw new BeforeDispatchFailure();}
            return;
        }
        var options=new Properties();
        options.setProperty("mail.smtp.starttls.enable","true");
        options.setProperty("mail.smtp.starttls.required","true");
        options.setProperty("mail.smtp.ssl.checkserveridentity","true");
        options.setProperty("mail.smtp.connectiontimeout","5000");
        options.setProperty("mail.smtp.timeout","5000");
        options.setProperty("mail.smtp.writetimeout","5000");
        var session=Session.getInstance(options);
        boolean sending=false;
        try (Transport sender=session.getTransport("smtp")) {
            var message=new MimeMessage(session);
            message.setFrom(new InternetAddress(setting("SMTP_FROM"),true));
            message.setRecipient(Message.RecipientType.TO,new InternetAddress(recipient,true));
            message.setSubject(subject,StandardCharsets.UTF_8.name());
            message.setText(intro+"\n\n"+link,StandardCharsets.UTF_8.name());
            String username=setting("SMTP_USER");
            sender.connect(setting("SMTP_HOST"),env.getProperty("SMTP_PORT",Integer.class,587),
                username.isBlank()?null:username,username.isBlank()?null:setting("SMTP_PASSWORD"));
            sending=true;
            sender.sendMessage(message,message.getAllRecipients());
        } catch (MessagingException ex) {
            if(!sending) throw new BeforeDispatchFailure();
            throw new IllegalArgumentException("Account email delivery is unavailable.");
        }
    }

    private void publishLocalNotice(java.nio.file.Path mailbox,java.util.UUID key,String content) throws java.io.IOException {
        var target=mailbox.resolve("notice-"+key+".txt");
        var staging=java.nio.file.Files.createTempFile(mailbox,".notice-",".tmp");
        try {
            java.nio.file.Files.writeString(staging,content,StandardCharsets.UTF_8);
            // Publish a complete local message once, including when an operator replays the same delivery.
            try { java.nio.file.Files.createLink(target,staging); }
            catch(java.nio.file.FileAlreadyExistsException alreadyDelivered) { }
        } finally { java.nio.file.Files.deleteIfExists(staging); }
    }
}


