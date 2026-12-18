package com.arc_e_tect.examples.mfeadapter;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterErrors;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.MfeAdapterProxy;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * The operations of the MFA's contract, {@code openapi/mfa-api.yaml}: one mapping each, named
 * after its {@code operationId}, which forwards the request to Family Ties with the framework's
 * {@link MfeAdapterProxy}.
 *
 * <p>What the MFA serves is here, so the build compares it with the contract: the Shadow API
 * Detector fails on a mapping the contract doesn't describe, and the Mirage API Detector on an
 * operation without a mapping. The framework's catch-all controller is off
 * ({@code mfe-adapter.catch-all-proxy.enabled=false}), so nothing else is served.
 */
@RestController
@MfeAdapterErrors
public class FamilyTiesController {

    private final MfeAdapterProxy proxy;

    public FamilyTiesController(MfeAdapterProxy proxy) {
        this.proxy = proxy;
    }

    @PostMapping("/v1/familyties")
    ResponseEntity<byte[]> addPerson(HttpServletRequest request) throws IOException {
        return proxy.forward(request);
    }

    @GetMapping("/v1/familyties/lastnames/{lastName}")
    ResponseEntity<byte[]> findByLastName(HttpServletRequest request) throws IOException {
        return proxy.forward(request);
    }

    @DeleteMapping("/v1/familyties/lastnames/{lastName}")
    ResponseEntity<byte[]> deletePerson(HttpServletRequest request) throws IOException {
        return proxy.forward(request);
    }

    @PostMapping("/v1/familyties/relationships")
    ResponseEntity<byte[]> addRelationship(HttpServletRequest request) throws IOException {
        return proxy.forward(request);
    }

    @GetMapping("/v1/familyties/relationships/{type}/lastnames/{lastName}")
    ResponseEntity<byte[]> findRelations(HttpServletRequest request) throws IOException {
        return proxy.forward(request);
    }
}
