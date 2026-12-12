package com.myoxylog.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on {@code @Scheduled} jobs (e.g. removing photos that were never saved). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SchedulingConfig {}
