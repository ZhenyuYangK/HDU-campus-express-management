package cn.edu.hdu.express.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

@Component
public class PickupCodeGenerator {
    private static final String SYMBOLS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private final SecureRandom random = new SecureRandom();

    public String next(String previous) {
        for (int attempt = 0; attempt < 8; attempt++) {
            var code = new StringBuilder(6);
            for (int i = 0; i < 6; i++)
                code.append(SYMBOLS.charAt(random.nextInt(SYMBOLS.length())));
            if (!code.toString().equals(previous)) return code.toString();
        }
        throw cn.edu.hdu.express.common.exception.ApiException.unavailable("生成取件码失败");
    }
}
