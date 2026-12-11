package com.cloudsec.monitor.blocklist;

import com.cloudsec.monitor.common.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IpBlocklistServiceTest {

    @Mock
    private IpBlocklistRepository repository;

    @Mock
    private IpAllowlistRepository allowlistRepository;

    @InjectMocks
    private IpBlocklistService service;

    @Test
    void blockIpRejectsNonIpInput() {
        assertThrows(ApiException.class, () ->
                service.blockIp("not-an-ip", "ADMIN_MANUAL", "test", Duration.ofHours(1)));
        assertThrows(ApiException.class, () ->
                service.blockIp("10.0.0.0/24", "ADMIN_MANUAL", "test", Duration.ofHours(1)));
    }

    @Test
    void addAllowlistCidrValidatesPrefixBoundsAndIpv6Defaults() {
        assertThrows(ApiException.class, () ->
                service.addAllowlistCidr("10.20.0.0/99", "bad prefix", UUID.randomUUID()));
        assertThrows(ApiException.class, () ->
                service.addAllowlistCidr("10.20.0.0/abc", "bad prefix", UUID.randomUUID()));
        assertThrows(ApiException.class, () ->
                service.addAllowlistCidr("not-a-cidr", "bad ip", UUID.randomUUID()));

        when(allowlistRepository.existsByCidr("2001:db8::1/128")).thenReturn(false);
        when(allowlistRepository.save(any(IpAllowlist.class))).thenAnswer(inv -> inv.getArgument(0));
        IpAllowlist saved = service.addAllowlistCidr("2001:db8::1", "IPv6 host", UUID.randomUUID());
        assertEquals("2001:db8::1/128", saved.getCidr());
    }
}
