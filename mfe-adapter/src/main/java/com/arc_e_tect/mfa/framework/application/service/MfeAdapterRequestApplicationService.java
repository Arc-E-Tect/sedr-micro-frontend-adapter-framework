package com.arc_e_tect.book.sedr.mfeadapter.application.service;

import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.AuthenticationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.exception.ValidationException;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedResponse;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.RelayedToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.UserToken;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ValidationResult;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.inbound.HandleRequestUseCase;
import com.arc_e_tect.book.sedr.mfeadapter.domain.port.outbound.MicroserviceClientPort;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestTransformer;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.RequestValidator;
import com.arc_e_tect.book.sedr.mfeadapter.domain.spi.ResponseTransformer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Application service that orchestrates the MFA's core request-handling flow:
 * <ol>
 *   <li>Get the token for the microservice: the inner token for the user token, or the
 *       user token itself (skipped when the microservice gets none).</li>
 *   <li>Run all applicable {@link RequestValidator}s.</li>
 *   <li>Run all applicable {@link RequestTransformer}s.</li>
 *   <li>Forward the request to the microservice.</li>
 *   <li>Run all applicable {@link ResponseTransformer}s.</li>
 *   <li>Return the (possibly transformed) response.</li>
 * </ol>
 */
public class MfeAdapterRequestApplicationService implements HandleRequestUseCase {

    private static final Logger log = LoggerFactory.getLogger(MfeAdapterRequestApplicationService.class);

    private final Function<UserToken, ? extends RelayedToken> microserviceToken;
    private final MicroserviceClientPort microserviceClient;
    private final List<RequestValidator> requestValidators;
    private final List<RequestTransformer> requestTransformers;
    private final List<ResponseTransformer> responseTransformers;

    /**
     * @param microserviceToken    gives the token for the microservice, such as the inner token,
     *                             for the user token; {@code null} when there is none to give
     * @param microserviceClient   the client that forwards requests to the microservice
     * @param requestValidators    the request validators, in order
     * @param requestTransformers  the request transformers, in order
     * @param responseTransformers the response transformers, in order
     */
    public MfeAdapterRequestApplicationService(
            Function<UserToken, ? extends RelayedToken> microserviceToken,
            MicroserviceClientPort microserviceClient,
            List<RequestValidator> requestValidators,
            List<RequestTransformer> requestTransformers,
            List<ResponseTransformer> responseTransformers) {
        this.microserviceToken = microserviceToken;
        this.microserviceClient = microserviceClient;
        this.requestValidators = requestValidators;
        this.requestTransformers = requestTransformers;
        this.responseTransformers = responseTransformers;
    }

    @Override
    public ProxiedResponse handle(ProxiedRequest request, UserToken userToken) {
        log.debug("Handling proxied request: {} {}", request.getMethod(), request.getPath());

        // 1. A token for the microservice needs the user's token; checked here, without a remote call
        if (microserviceToken != null && userToken == null) {
            throw new AuthenticationException("The session holds no user token");
        }

        // 2. Run validators, before the token exchange, so an invalid request costs no call to the Authorization Service
        validate(request);

        // 3. Get the token for the microservice — conditional on config
        RelayedToken token = null;
        if (microserviceToken != null) {
            token = microserviceToken.apply(userToken);
        } else {
            log.debug("No token for the microservice – token exchange and the relay of the user token are off");
        }

        // 4. Apply request transformers
        ProxiedRequest transformedRequest = applyRequestTransformers(request);

        // 5. Forward to microservice
        ProxiedResponse msResponse = microserviceClient.forward(transformedRequest, token);

        // 6. Apply response transformers
        return applyResponseTransformers(msResponse, request);
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private void validate(ProxiedRequest request) {
        List<String> errors = new ArrayList<>();
        for (RequestValidator validator : requestValidators) {
            if (validator.supports(request)) {
                ValidationResult result = validator.validate(request);
                if (!result.valid()) {
                    errors.addAll(result.errors());
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    private ProxiedRequest applyRequestTransformers(ProxiedRequest request) {
        ProxiedRequest current = request;
        for (RequestTransformer transformer : requestTransformers) {
            if (transformer.supports(current)) {
                current = transformer.transform(current);
            }
        }
        return current;
    }

    private ProxiedResponse applyResponseTransformers(ProxiedResponse response, ProxiedRequest request) {
        ProxiedResponse current = response;
        for (ResponseTransformer transformer : responseTransformers) {
            if (transformer.supports(current)) {
                current = transformer.transform(current, request);
            }
        }
        return current;
    }
}
