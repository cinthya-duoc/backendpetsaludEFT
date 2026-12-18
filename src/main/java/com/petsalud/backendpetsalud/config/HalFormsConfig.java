package com.petsalud.backendpetsalud.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.hateoas.config.EnableHypermediaSupport;
import static org.springframework.hateoas.config.EnableHypermediaSupport.HypermediaType.*;

/** Conserva HAL y habilita HAL-FORMS para describir acciones como el canje. */
@Configuration
@EnableHypermediaSupport(type = {HAL, HAL_FORMS})
public class HalFormsConfig {}
