package com.rosgard.transaction;

import jakarta.interceptor.InterceptorBinding;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Inherited
@InterceptorBinding
@Retention(RetentionPolicy.RUNTIME) // оставляет аннотацию в скомпилированном коде, иначе контейнер её не увидит
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface SerializableIsolation {
}
