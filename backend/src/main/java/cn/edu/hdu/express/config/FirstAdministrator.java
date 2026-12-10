package cn.edu.hdu.express.config;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.dto.request.AccountRequests;
import cn.edu.hdu.express.service.AccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.stream.Stream;

@Component
public class FirstAdministrator implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(FirstAdministrator.class);
    private final Environment environment;
    private final AccountService accounts;

    public FirstAdministrator(Environment environment, AccountService accounts) {
        this.environment = environment;
        this.accounts = accounts;
    }

    @Override
    public void run(ApplicationArguments args) {
        var number = setting("NO");
        var name = setting("NAME");
        var phone = setting("PHONE");
        var password = setting("PASSWORD");
        if (Stream.of(number, name, phone, password).allMatch(String::isEmpty)) return;
        try {
            if (accounts.bootstrap(new AccountRequests.Create(number, name, phone, "admin", password))) {
                LOG.info("首个管理员已初始化，首次登录须修改密码");
            }
        } catch (ApiException error) {
            throw new IllegalStateException("首个管理员初始化失败，请检查本机配置字段及格式");
        }
    }

    private String setting(String suffix) {
        return environment.getProperty("EXPRESS_BOOTSTRAP_ADMIN_" + suffix, "");
    }
}
