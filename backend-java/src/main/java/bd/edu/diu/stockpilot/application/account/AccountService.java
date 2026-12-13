package bd.edu.diu.stockpilot.application.account;

import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.user.User;
import bd.edu.diu.stockpilot.repository.UserRepository;
import bd.edu.diu.stockpilot.util.Checks;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

public final class AccountService {
  private final UserRepository repository;
  private final UserFactory factory;
  private final PasswordEncoder passwords;
  private final TransactionTemplate transactions;
  private final Clock clock;
  private final boolean bootstrapEnabled;
  private final PasswordPolicy passwordPolicy;

  public AccountService(
      UserRepository repository,
      UserFactory factory,
      PasswordEncoder passwords,
      TransactionTemplate transactions,
      Clock clock,
      boolean bootstrapEnabled) {
    this(
        repository,
        factory,
        passwords,
        transactions,
        clock,
        bootstrapEnabled,
        new PasswordPolicy(false));
  }

  public AccountService(
      UserRepository repository,
      UserFactory factory,
      PasswordEncoder passwords,
      TransactionTemplate transactions,
      Clock clock,
      boolean bootstrapEnabled,
      PasswordPolicy passwordPolicy) {
    this.passwordPolicy = passwordPolicy;
    this.repository = repository;
    this.factory = factory;
    this.passwords = passwords;
    this.transactions = transactions;
    this.clock = clock;
    this.bootstrapEnabled = bootstrapEnabled;
  }

  public User register(
      String email, String password, String name, Role role, String phone, String address) {
    if (role != Role.FARMER && role != Role.TRADER) {
      throw new AccountException(
          AccountException.Kind.FORBIDDEN, "Public registration permits FARMER or TRADER only");
    }
    User user =
        factory.create(
            UUID.randomUUID().toString(),
            normalizeEmail(email),
            name,
            role,
            AccountStatus.PENDING,
            required(phone, "Phone"),
            required(address, "Address"));
    passwordPolicy.validate(password);
    String encoded = passwords.encode(password);
    return create(user, encoded, user.getId(), "ACCOUNT_CREATED");
  }

  public User createPrivileged(
      String actorId, String email, String password, String name, Role role) {
    requireRepresentativeManager(actorId, role);
    if (role != Role.WAREHOUSE_STAFF
        && role != Role.WAREHOUSE_MANAGER
        && role != Role.MARKET_REPRESENTATIVE
        && role != Role.MARKET_ADMIN) {
      throw new AccountException(
          AccountException.Kind.FORBIDDEN, "Select a warehouse or market operational role");
    }
    User user =
        factory.create(
            UUID.randomUUID().toString(),
            normalizeEmail(email),
            name,
            role,
            AccountStatus.ACTIVE,
            null,
            null);
    passwordPolicy.validate(password);
    String encoded = passwords.encode(password);
    try {
      return transactions.execute(
          status -> {
            requireRepresentativeManager(actorId, role);
            repository.insert(user, encoded, clock.instant());
            repository.audit(actorId, "PRIVILEGED_ACCOUNT_CREATED", user.getId(), clock.instant());
            return user;
          });
    } catch (DuplicateKeyException error) {
      throw new AccountException(
          AccountException.Kind.CONFLICT, "Account data conflicts with an existing account");
    }
  }

  public User bootstrapAdministrator(String email, String password, String name) {
    if (!bootstrapEnabled) {
      throw new AccountException(
          AccountException.Kind.FORBIDDEN, "Administrator bootstrap is explicitly disabled");
    }
    passwordPolicy.validate(password);
    User user =
        factory.create(
            UUID.randomUUID().toString(),
            normalizeEmail(email),
            name,
            Role.SYSTEM_ADMIN,
            AccountStatus.ACTIVE,
            null,
            null);
    String hash = passwords.encode(password);
    return transactions.execute(
        status -> {
          if (repository.countAdministrators() != 0) {
            throw new AccountException(
                AccountException.Kind.CONFLICT,
                "Administrator already exists; bootstrap never resets an account");
          }
          repository.insert(user, hash, clock.instant());
          repository.audit(user.getId(), "ADMIN_BOOTSTRAPPED", user.getId(), clock.instant());
          return user;
        });
  }

  private User create(User user, String encoded, String actorId, String operation) {
    try {
      return transactions.execute(
          status -> {
            repository.insert(user, encoded, clock.instant());
            repository.audit(actorId, operation, user.getId(), clock.instant());
            return user;
          });
    } catch (DuplicateKeyException error) {
      throw new AccountException(
          AccountException.Kind.CONFLICT, "Account data conflicts with an existing account");
    }
  }

  public User ownProfile(String actorId) {
    return requireActive(actorId).getUser();
  }

  public User getUser(String actorId, String targetId) {
    User target = existing(Checks.id(targetId)).getUser();
    requireRepresentativeManager(actorId, target.getRole());
    return target;
  }

  public UserPage listUsers(
      String actorId,
      Role role,
      AccountStatus status,
      String query,
      int page,
      int size,
      String sort) {
    if (requireActive(actorId).getUser().getRole() == Role.MARKET_ADMIN) {
      if (role != null && role != Role.MARKET_REPRESENTATIVE)
        throw new AccountException(
            AccountException.Kind.FORBIDDEN, "Market administrators manage representatives only");
      role = Role.MARKET_REPRESENTATIVE;
    } else requireAdministrator(actorId);
    if (page < 0
        || page > 1000000
        || size < 1
        || size > 100
        || (query != null && query.length() > 120)
        || (!"email".equals(sort) && !"createdAt".equals(sort))) {
      throw new AccountException(
          AccountException.Kind.INVALID, "Invalid page, size, query or sort");
    }
    return repository.search(role, status, query, page, size, sort);
  }

  public User updateOwnProfile(
      String actorId, String name, String phone, String address, String key) {
    return updateProfile(actorId, actorId, name, phone, address, key, false);
  }

  public User updateAdministrativeProfile(
      String actorId, String targetId, String name, String phone, String address, String key) {
    return updateProfile(actorId, Checks.id(targetId), name, phone, address, key, true);
  }

  private User updateProfile(
      String actorId,
      String targetId,
      String name,
      String phone,
      String address,
      String key,
      boolean administrative) {
    validateKey(key);
    String operation = administrative ? "ADMIN_PROFILE_UPDATED" : "OWN_PROFILE_UPDATED";
    String hash = fingerprint(targetId, name, phone, address);
    return transactions.execute(
        status -> {
          if (administrative) {
            requireRepresentativeManager(actorId, existing(targetId).getUser().getRole());
          } else {
            requireActive(actorId);
          }
          Optional<User> replay = replay(actorId, operation, key, hash);
          if (replay.isPresent()) {
            return replay.get();
          }
          User updated = factory.updateProfile(existing(targetId).getUser(), name, phone, address);
          repository.updateProfile(updated);
          repository.audit(actorId, operation, targetId, clock.instant());
          repository.saveReceipt(actorId, operation, key, hash, targetId, clock.instant());
          return updated;
        });
  }

  public User changeStatus(
      String actorId, String targetId, AccountStatus newStatus, String reason, String key) {
    targetId = Checks.id(targetId);
    if (newStatus == null || newStatus == AccountStatus.PENDING) {
      throw new AccountException(
          AccountException.Kind.INVALID, "Status must be ACTIVE or SUSPENDED");
    }
    required(reason, "Status reason");
    validateKey(key);
    final String target = targetId;
    String hash = fingerprint(target, newStatus.name(), reason);
    return transactions.execute(
        transaction -> {
          requireRepresentativeManager(actorId, existing(target).getUser().getRole());
          if (actorId.equals(target)) {
            throw new AccountException(
                AccountException.Kind.FORBIDDEN, "Administrators cannot change their own status");
          }
          Optional<User> replay = replay(actorId, "STATUS_CHANGED", key, hash);
          if (replay.isPresent()) {
            return replay.get();
          }
          User user = existing(target).getUser();
          if (user.getStatus() != newStatus) {
            user.changeStatus(newStatus);
            repository.updateStatus(target, newStatus);
            repository.audit(
                actorId,
                newStatus == AccountStatus.ACTIVE ? "ACCOUNT_ACTIVATED" : "ACCOUNT_DEACTIVATED",
                target,
                clock.instant());
          }
          repository.saveReceipt(actorId, "STATUS_CHANGED", key, hash, target, clock.instant());
          return user;
        });
  }

  public void changePassword(String actorId, String currentPassword, String newPassword) {
    passwordPolicy.validate(newPassword);
    StoredAccount snapshot = requireActive(actorId);
    if (currentPassword == null
        || !passwords.matches(currentPassword, snapshot.getPasswordHash())) {
      throw new AccountException(AccountException.Kind.UNAUTHENTICATED, "Authentication failed");
    }
    if (newPassword.equals(currentPassword)) {
      throw new AccountException(
          AccountException.Kind.INVALID, "New password must differ from current password");
    }
    String encoded = passwords.encode(newPassword);
    transactions.executeWithoutResult(
        status -> {
          requireActive(actorId);
          if (!repository.updatePassword(actorId, encoded, snapshot.getAuthenticationVersion())) {
            throw new AccountException(
                AccountException.Kind.CONFLICT, "Account changed; sign in again");
          }
          repository.audit(actorId, "PASSWORD_CHANGED", actorId, clock.instant());
        });
  }

  public User recordLogin(String actorId, long expectedVersion) {
    return transactions.execute(
        status -> {
          StoredAccount current = requireActive(actorId);
          if (current.getAuthenticationVersion() != expectedVersion) {
            throw new AccountException(
                AccountException.Kind.UNAUTHENTICATED, "Authentication failed");
          }
          repository.audit(actorId, "AUTHENTICATION_SUCCEEDED", actorId, clock.instant());
          return current.getUser();
        });
  }

  public StoredAccount requireActive(String id) {
    StoredAccount account = existing(id);
    if (account.getUser().getStatus() != AccountStatus.ACTIVE) {
      throw new AccountException(AccountException.Kind.UNAUTHENTICATED, "Authentication required");
    }
    return account;
  }

  private void requireRepresentativeManager(String actorId, Role target) {
    Role actorRole = requireActive(actorId).getUser().getRole();
    if (actorRole == Role.SYSTEM_ADMIN
        || actorRole == Role.MARKET_ADMIN && target == Role.MARKET_REPRESENTATIVE) return;
    throw new AccountException(
        AccountException.Kind.FORBIDDEN, "This account cannot manage the selected role");
  }

  private void requireAdministrator(String id) {
    if (!requireActive(id).getUser().canPerform(Operation.MANAGE_ACCOUNTS)) {
      throw new AccountException(AccountException.Kind.FORBIDDEN, "Administrative access required");
    }
  }

  private StoredAccount existing(String id) {
    return repository
        .findById(id)
        .orElseThrow(
            () -> new AccountException(AccountException.Kind.NOT_FOUND, "Account not found"));
  }

  private Optional<User> replay(String actorId, String operation, String key, String hash) {
    Optional<MutationReceipt> receipt = repository.findReceipt(actorId, operation, key);
    if (receipt.isEmpty()) {
      return Optional.empty();
    }
    if (!MessageDigest.isEqual(
        receipt.get().getRequestHash().getBytes(StandardCharsets.US_ASCII),
        hash.getBytes(StandardCharsets.US_ASCII))) {
      throw new AccountException(
          AccountException.Kind.CONFLICT, "Idempotency key was used for different input");
    }
    return Optional.of(existing(receipt.get().getResultId()).getUser());
  }

  public static String normalizeEmail(String value) {
    return required(value, "Email").toLowerCase(Locale.ROOT);
  }

  public static void validatePassword(String value) {
    new PasswordPolicy(false).validate(value);
  }

  private static String required(String value, String field) {
    if (value == null) {
      throw new AccountException(AccountException.Kind.INVALID, field + " is required");
    }
    return Checks.text(value, field);
  }

  private static void validateKey(String key) {
    if (key == null || key.length() < 8 || key.length() > 128 || !key.matches("[A-Za-z0-9_-]+")) {
      throw new AccountException(
          AccountException.Kind.PRECONDITION, "A bounded Idempotency-Key header is required");
    }
  }

  private static String fingerprint(String... fields) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      for (String field : fields) {
        byte[] bytes = field == null ? new byte[0] : field.getBytes(StandardCharsets.UTF_8);
        digest.update((byte) (field == null ? 0 : 1));
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
        digest.update(bytes);
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException("SHA-256 unavailable", error);
    }
  }
}
