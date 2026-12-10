package cn.edu.hdu.express.config;

import cn.edu.hdu.express.entity.Role;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Access {
    boolean anonymous() default false;
    boolean allowPasswordChangeRequired() default false;
    Role[] roles() default {};
}
