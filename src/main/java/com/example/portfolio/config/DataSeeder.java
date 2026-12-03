package com.example.portfolio.config;

import com.example.portfolio.entity.Role;
import com.example.portfolio.entity.Template;
import com.example.portfolio.entity.User;
import com.example.portfolio.repository.TemplateRepository;
import com.example.portfolio.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Seeds the three built-in templates and the default admin account on first start. */
@Component
public class DataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final TemplateRepository templates;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String adminUser;
    private final String adminPass;

    public DataSeeder(TemplateRepository templates, UserRepository users, PasswordEncoder encoder,
                      @Value("${app.admin.username}") String adminUser,
                      @Value("${app.admin.password}") String adminPass) {
        this.templates = templates;
        this.users = users;
        this.encoder = encoder;
        this.adminUser = adminUser;
        this.adminPass = adminPass;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed("aurora", "Aurora", "Dark canvas with a soft glow and a card grid. Built for visual, project-heavy profiles.", "#7c8cff", 1);
        seed("paper", "Paper", "Editorial light layout with serif type and ruled project entries. Reads like a printed one-pager.", "#9c2f2f", 2);
        seed("terminal", "Terminal", "Monospace, green-on-black shell prompt style. For people who live in the command line.", "#3ddc84", 3);

        if (!users.existsByUsernameIgnoreCase(adminUser)) {
            User u = new User();
            u.setUsername(adminUser);
            u.setPasswordHash(encoder.encode(adminPass));
            u.setRole(Role.ADMIN);
            users.save(u);
            log.info("Created default admin account '{}'", adminUser);
        }
    }

    private void seed(String key, String name, String desc, String accent, int order) {
        if (templates.findByTemplateKey(key).isPresent()) return;
        Template t = new Template();
        t.setTemplateKey(key);
        t.setName(name);
        t.setDescription(desc);
        t.setAccent(accent);
        t.setSortOrder(order);
        templates.save(t);
    }
}
