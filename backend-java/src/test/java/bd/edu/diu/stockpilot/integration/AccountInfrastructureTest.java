package bd.edu.diu.stockpilot.integration;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.config.AccountConfiguration;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.security.AuthThrottle;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class AccountInfrastructureTest {
    private final UserFactory factory=new UserFactory();
    @Test void factoryReusesAllFiveExistingDomainSubtypes() {
        Class<?>[] types={Farmer.class,Trader.class,WarehouseStaff.class,WarehouseManager.class,SystemAdmin.class};
        Role[] roles={Role.FARMER,Role.TRADER,Role.WAREHOUSE_STAFF,Role.WAREHOUSE_MANAGER,Role.SYSTEM_ADMIN};
        for (int index=0;index<roles.length;index++) {
            User user=factory.create(UUID.randomUUID().toString(),"fixture@example.invalid","Synthetic user",
                    roles[index],AccountStatus.ACTIVE,"Synthetic phone","Synthetic address");
            assertInstanceOf(types[index],user);
            assertEquals(roles[index],user.getRole());
            assertEquals(roles[index]==Role.SYSTEM_ADMIN,user.canPerform(Operation.MANAGE_ACCOUNTS));
        }
    }
    @Test void profileReconstructionPreservesProtectedIdentityAndOriginalObject() {
        User original=factory.create(UUID.randomUUID().toString(),"fixture@example.invalid","Before",Role.FARMER,
                AccountStatus.ACTIVE,"Old phone","Old address");
        User updated=factory.updateProfile(original,"After","New phone",null);
        assertInstanceOf(Farmer.class,updated);
        assertEquals(original.getId(),updated.getId());
        assertEquals(original.getEmail(),updated.getEmail());
        assertEquals(original.getRole(),updated.getRole());
        assertEquals(original.getStatus(),updated.getStatus());
        assertEquals("Before",original.getDisplayName());
        assertEquals("After",updated.getDisplayName());
        assertEquals("Old address",((Customer)updated).getAddress());
    }
    @Test void staffContactFieldsAreRejected() {
        User staff=factory.create(UUID.randomUUID().toString(),"fixture@example.invalid","Staff",Role.WAREHOUSE_STAFF,
                AccountStatus.ACTIVE,null,null);
        assertThrows(AccountException.class,()->factory.updateProfile(staff,null,"Contact",null));
    }
    @Test void passwordEncoderUsesSaltedArgon2idAndRejectsWrongPassword() {
        var encoder=new AccountConfiguration().passwordEncoder();
        String fixture="Synthetic-only-password!2026";
        String first=encoder.encode(fixture);
        assertTrue(first.startsWith("$argon2id$v=19$m=19456,t=2,p=1$"));
        assertNotEquals(first,encoder.encode(fixture));
        assertTrue(encoder.matches(fixture,first));
        assertFalse(encoder.matches("Wrong synthetic password",first));
    }
    @Test void limiterSeparatesKeysAndExpiresWindows() {
        MutableClock clock=new MutableClock();
        AuthThrottle limiter=new AuthThrottle(clock);
        limiter.consume("login:one",2,Duration.ofMinutes(1));
        limiter.consume("login:one",2,Duration.ofMinutes(1));
        AccountException error=assertThrows(AccountException.class,()->limiter.consume("login:one",2,Duration.ofMinutes(1)));
        assertEquals(AccountException.Kind.RATE_LIMITED,error.getKind());
        limiter.consume("login:two",2,Duration.ofMinutes(1));
        clock.now=clock.now.plusSeconds(60);
        assertDoesNotThrow(()->limiter.consume("login:one",2,Duration.ofMinutes(1)));
    }
    @Test void limiterBoundsNumberOfDistinctKeys() {
        AuthThrottle limiter=new AuthThrottle(new MutableClock());
        for (int index=0;index<10000;index++) { limiter.consume("key:"+index,1,Duration.ofMinutes(1)); }
        assertThrows(AccountException.class,()->limiter.consume("overflow",1,Duration.ofMinutes(1)));
    }
    @Test void passwordValidationRejectsInvalidLengths() {
        assertThrows(AccountException.class,()->AccountService.validatePassword(null));
        assertThrows(AccountException.class,()->AccountService.validatePassword("short"));
        assertThrows(AccountException.class,()->AccountService.validatePassword("x".repeat(129)));
        assertDoesNotThrow(()->AccountService.validatePassword("Synthetic-valid-password"));
    }
    private static final class MutableClock extends Clock {
        private Instant now=Instant.parse("2026-12-10T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
