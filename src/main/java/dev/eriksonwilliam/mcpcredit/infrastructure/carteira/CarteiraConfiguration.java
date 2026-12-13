package dev.eriksonwilliam.mcpcredit.infrastructure.carteira;

import dev.eriksonwilliam.mcpcredit.application.CarteiraConsulta;
import dev.eriksonwilliam.mcpcredit.application.ConsultasDeCredito;
import dev.eriksonwilliam.mcpcredit.application.SimulacoesDeCredito;
import dev.eriksonwilliam.mcpcredit.domain.GeradorDeCarteira;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PropriedadesDaCarteira.class)
public class CarteiraConfiguration {

    @Bean
    CarteiraConsulta carteiraConsulta(PropriedadesDaCarteira propriedades) {
        return new CarteiraEmMemoria(new GeradorDeCarteira().gerar(
                propriedades.seed(), propriedades.quantidadeDeClientes(), propriedades.dataReferencia()));
    }

    @Bean
    ConsultasDeCredito consultasDeCredito(CarteiraConsulta carteira) {
        return new ConsultasDeCredito(carteira);
    }

    @Bean
    SimulacoesDeCredito simulacoesDeCredito(CarteiraConsulta carteira) {
        return new SimulacoesDeCredito(carteira);
    }
}
