package bd.edu.diu.stockpilot.application.inventory;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.application.inventory.InventoryData.*;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.*;
import bd.edu.diu.stockpilot.util.Checks;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;

/** Database transaction boundary. Domain constructors and methods own actual intake behavior. */
public final class IntakeService {
    private final InventoryRepository inventory;
    private final CatalogRepository catalog;
    private final UserRepository users;
    private final AccountService accounts;
    private final UserFactory factory;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final BookingLedger bookings;
    public IntakeService(InventoryRepository inventory,CatalogRepository catalog,UserRepository users,AccountService accounts,
                         UserFactory factory,TransactionTemplate transactions,Clock clock,BookingLedger bookings) {
        this.inventory=inventory; this.catalog=catalog; this.users=users; this.accounts=accounts;
        this.factory=factory; this.transactions=transactions; this.clock=clock; this.bookings=bookings;
    }
    private User actor(String id) { return accounts.requireActive(id).getUser(); }
    private boolean customer(User user) { return user instanceof Customer; }
    private void forbidden() { throw new AccountException(AccountException.Kind.FORBIDDEN,"Operation is not permitted"); }
    private void conflict(String message) { throw new AccountException(AccountException.Kind.CONFLICT,message); }
    private void notFound() { throw new AccountException(AccountException.Kind.NOT_FOUND,"Inventory resource not found"); }
    private void readable(User user,Request r) {
        if (customer(user)) { if (!user.getId().equals(r.getOwnerId())) { notFound(); } }
        else if ((user.getRole()!=Role.WAREHOUSE_STAFF && user.getRole()!=Role.WAREHOUSE_MANAGER)
                || !catalog.assigned(r.getWarehouseId(),user.getId())) { notFound(); }
    }
    private User operator(String actorId,Request r,Operation operation) {
        User user=actor(actorId);
        if (!user.canPerform(operation) || !catalog.assigned(r.getWarehouseId(),actorId)) { forbidden(); }
        if (!catalog.warehouse(r.getWarehouseId()).isActive()) { conflict("Warehouse is inactive"); }
        return user;
    }
    private void canList(User user) {
        if (!customer(user) && user.getRole()!=Role.WAREHOUSE_STAFF && user.getRole()!=Role.WAREHOUSE_MANAGER) { forbidden(); }
    }
    public Request request(String actorId,String id) {
        return transactions.execute(status->{ User user=actor(actorId); Request r=inventory.request(Checks.id(id)); readable(user,r); return r; });
    }
    public Batch batch(String actorId,String id) {
        return transactions.execute(status->{ Batch b=inventory.batch(Checks.id(id)); readable(actor(actorId),inventory.request(b.getRequestId())); return b; });
    }
    public Batch deposit(String actorId,String id) {
        return transactions.execute(status->{ Batch b=inventory.deposit(Checks.id(id)); readable(actor(actorId),inventory.request(b.getRequestId())); return b; });
    }
    public void warehouseScope(String actorId,String id) {
        User user=actor(actorId);
        if (customer(user) || user.getRole()==Role.SYSTEM_ADMIN || !catalog.assigned(Checks.id(id),actorId)) { forbidden(); }
    }
    public void unitScope(String actorId,String id) {
        String warehouse=catalog.unit(Checks.id(id)).getWarehouseId();
        if (warehouse==null) { forbidden(); }
        warehouseScope(actorId,warehouse);
    }
    public CatalogPage<Request> requests(String actorId,InventoryFilter filter) {
        return transactions.execute(status->{ User user=actor(actorId); canList(user); return inventory.requests(actorId,customer(user),filter); });
    }
    public CatalogPage<Batch> batches(String actorId,InventoryFilter filter) {
        return transactions.execute(status->{ User user=actor(actorId); canList(user); return inventory.batches(actorId,customer(user),filter); });
    }
    public List<Map<String,Object>> summaries(String actorId,InventoryFilter filter,String group) {
        return transactions.execute(status->{ User user=actor(actorId); canList(user); return inventory.summaries(actorId,customer(user),filter,group); });
    }
    public CatalogPage<Map<String,Object>> movements(String actorId,InventoryFilter filter) {
        return transactions.execute(status->{ User user=actor(actorId); canList(user); return inventory.movements(actorId,customer(user),filter); });
    }
    public Map<String,Object> movement(String actorId,String id) {
        return transactions.execute(status->{ Map<String,Object> m=inventory.movement(Checks.id(id)); batch(actorId,(String)m.get("batchId")); return m; });
    }
    public List<Map<String,Object>> inspections(String actorId,String id) { return transactions.execute(status->{ request(actorId,id); return inventory.inspections(id); }); }
    public List<Map<String,Object>> events(String actorId,String id) { return transactions.execute(status->{ request(actorId,id); return inventory.events(id); }); }
    private String hash(Object... fields) {
        try {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for (Object field:fields) {
                byte[] value=String.valueOf(field).getBytes(StandardCharsets.UTF_8);
                digest.update((byte)(field==null ? 0 : 1)); digest.update(ByteBuffer.allocate(4).putInt(value.length).array()); digest.update(value);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) { throw new IllegalStateException("SHA256 unavailable",error); }
    }
    private String mutate(String actorId,String operation,String key,String hash,Runnable authorize,Supplier<String> action) {
        if (key==null || !key.matches("[A-Za-z0-9_-]{8,128}")) { throw new AccountException(AccountException.Kind.PRECONDITION,"A bounded Idempotency-Key is required"); }
        return transactions.execute(status->{
            authorize.run(); // SQLite IMMEDIATE serializes check-plus-write across connections/processes.
            Optional<MutationReceipt> old=users.findReceipt(actorId,operation,key);
            if (old.isPresent()) {
                if (!old.get().getRequestHash().equals(hash)) { conflict("Idempotency key was used for different input"); }
                return old.get().getResultId();
            }
            String result=action.get();
            inventory.complete(actorId,operation,key,hash,result,clock.instant());
            return result;
        });
    }
    public Request submit(String actorId,String productId,String warehouseId,BigDecimal quantity,LocalDate harvest,boolean ownProduce,
                          String supplier,StorageType preferred,BigDecimal estimate,Integer days,String notes,String key) {
        String result=mutate(actorId,"P06_REQUEST",key,hash(productId,warehouseId,quantity,harvest,ownProduce,supplier,preferred,estimate,days,notes),()->{
            if (!(actor(actorId) instanceof Customer)) { forbidden(); }
        },()->{
            Customer owner=(Customer)actor(actorId);
            if (owner instanceof Trader && supplier==null) { throw new IllegalArgumentException("Supplier/lot reference is required for a trader"); }
            var p=catalog.product(Checks.id(productId)); var w=catalog.warehouse(Checks.id(warehouseId));
            if (!p.isActive() || !catalog.category(p.getDomain().getCategory().getId()).isActive() || !w.isActive()) { conflict("Product/category or warehouse is inactive"); }
            if (preferred!=null && !p.getDomain().allows(preferred)) { conflict("Preferred storage type is not allowed for this product"); }
            if (estimate!=null) { Checks.money(estimate); }
            if (days!=null && (days<1 || days>3650) || notes!=null && notes.length()>1000) { throw new IllegalArgumentException("Invalid request metadata"); }
            StorageRequest model=new StorageRequest(UUID.randomUUID().toString(),owner,p.getDomain(),w.getDomain(),quantity,clock.instant(),harvest,ownProduce,supplier);
            inventory.insertRequest(new Request(model.getId(),owner.getId(),productId,warehouseId,model.getRequestedKg(),model.getSubmittedAt(),harvest,ownProduce,supplier,
                    RequestStatus.SUBMITTED,null,null,null,null,preferred,estimate,days,notes==null ? "" : notes.strip()));
            return model.getId();
        });
        return request(actorId,result);
    }

    /** Historical ACTIVE snapshots validate committed evidence only; never authorize today's caller. */
    private User historical(String id,Role recordedRole) {
        User current=users.findById(id).orElseThrow(()->new IllegalStateException("Retained account missing")).getUser();
        String phone=current instanceof Customer c ? c.getPhone() : null;
        String address=current instanceof Customer c ? c.getAddress() : null;
        return factory.create(id,current.getEmail(),current.getDisplayName(),recordedRole==null ? current.getRole() : recordedRole,AccountStatus.ACTIVE,phone,address);
    }
    private StorageRequest submittedModel(Request r) {
        Customer originalOwner=(Customer)historical(r.getOwnerId(),null);
        return new StorageRequest(r.getId(),originalOwner,catalog.product(r.getProductId()).getDomain(),catalog.warehouse(r.getWarehouseId()).getDomain(),
                r.getQuantityKg(),r.getSubmittedAt(),r.getHarvestOn(),r.isOwnProduce(),r.getSupplierLotReference());
    }
    private void replayInspection(StorageRequest model,Inspection i) {
        User inspector=historical(i.getInspectorId(),i.getInspectorRole());
        model.getWarehouse().assignStaff(inspector);
        model.inspect(inspector,i.getCondition(),i.isAccepted(),i.getInspectedAt(),i.getNotes());
    }
    private StorageRequest approvedModel(Request r) {
        StorageRequest model=submittedModel(r);
        if (r.getApprovalInspectionId()==null || r.getStatus()!=RequestStatus.APPROVED) { conflict("An approved request is required"); }
        replayInspection(model,inventory.inspection(r.getApprovalInspectionId()));
        WarehouseManager approver=(WarehouseManager)historical(r.getDecidedBy(),Role.WAREHOUSE_MANAGER);
        model.getWarehouse().assignStaff(approver);
        model.approve(approver,r.getDecidedAt());
        return model;
    }
    @SuppressWarnings("unchecked")
    private BookingTerms bookingTerms(Map<String,Object> booking) {
        return BookingTerms.read((Map<String,Object>)booking.get("terms"));
    }
    public Inspection inspect(String actorId,String requestId,BigDecimal received,ProductCondition condition,boolean accepted,BigDecimal temperature,String notes,String key) {
        return inspect(actorId,requestId,received,condition,accepted,temperature,notes,null,key);
    }
    public Inspection inspect(String actorId,String requestId,BigDecimal received,ProductCondition condition,boolean accepted,BigDecimal temperature,String notes,String packaging,String key) {
        String digest=packaging==null?hash(requestId,received,condition,accepted,temperature,notes):hash(requestId,received,condition,accepted,temperature,notes,packaging);
        String result=mutate(actorId,"P06_INSPECT",key,digest,()->operator(actorId,inventory.request(Checks.id(requestId)),Operation.INSPECT),()->{
            Request r=inventory.request(requestId);
            if (r.getStatus()!=RequestStatus.SUBMITTED && r.getStatus()!=RequestStatus.APPROVED) { conflict("A terminal request cannot be inspected"); }
            var booking = bookings.plan(requestId);
            if (!booking.isEmpty() && !"ARRIVED".equals(booking.get("phase"))) conflict("Record product arrival before physical inspection");
            if (!booking.isEmpty() && r.getStatus()==RequestStatus.APPROVED && !booking.containsKey("allocatedUnitId")) conflict("Choose a storage unit before receiving");
            BigDecimal agreed = booking.isEmpty()?r.getQuantityKg():bookingTerms(booking).quantity();
            BigDecimal receivedQuantity=validateReceived(received); // Domain quantity conventions; original requested quantity is never changed.
            BigDecimal measured=Objects.requireNonNull(temperature).setScale(2,java.math.RoundingMode.UNNECESSARY);
            measured.movePointRight(2).longValueExact();
            if (notes==null || notes.isBlank() || notes.length()>254) { throw new IllegalArgumentException("Meaningful inspection notes are required"); }
            StorageRequest model=submittedModel(r);
            if (accepted && (receivedQuantity.compareTo(agreed)>0 || condition==ProductCondition.SPOILED
                    || measured.compareTo(model.getProduct().getRequirements().getMinimumCelsius())<0
                    || measured.compareTo(model.getProduct().getRequirements().getMaximumCelsius())>0)) {
                conflict("Accepted goods must fit requested quantity and configured condition/temperature requirements");
            }
            User inspector=operator(actorId,r,Operation.INSPECT);
            model.getWarehouse().assignStaff(inspector);
            model.inspect(inspector,Objects.requireNonNull(condition),accepted,clock.instant(),notes);
            Inspection inspection=new Inspection(UUID.randomUUID().toString(),r.getId(),actorId,inspector.getRole(),clock.instant(),condition,accepted,measured,receivedQuantity,notes.strip(),
                    r.getStatus()==RequestStatus.APPROVED ? "RECEIPT" : "INTAKE");
            inventory.insertInspection(inspection);
            if (!booking.isEmpty() && packaging!=null && !packaging.isBlank())
                bookings.event(requestId,actorId,"PACKAGING_CHECKED",clock.instant(),Map.of("packagingCondition",packaging.strip()));
            return inspection.getId();
        });
        Inspection i=inventory.inspection(result); request(actorId,i.getRequestId()); return i;
    }
    private BigDecimal validateReceived(BigDecimal value) { return Checks.quantity(value); }
    public Request decision(String actorId,String requestId,boolean approve,String reason,String key) {
        String result=mutate(actorId,"P06_DECISION",key,hash(requestId,approve,reason),()->operator(actorId,inventory.request(Checks.id(requestId)),Operation.APPROVE),()->{
            Request r=inventory.request(requestId);
            if (r.getStatus()!=RequestStatus.SUBMITTED) { conflict("Only a submitted request can be decided"); }
            if (reason==null || reason.isBlank() || reason.length()>254) { throw new IllegalArgumentException("Decision reason is required"); }
            WarehouseManager manager=(WarehouseManager)operator(actorId,r,Operation.APPROVE);
            StorageRequest model=submittedModel(r); model.getWarehouse().assignStaff(manager);
            String evidence=null;
            if (approve) {
                if (users.findById(r.getOwnerId()).orElseThrow().getUser().getStatus()!=AccountStatus.ACTIVE) { conflict("Customer account is inactive"); }
                var product=catalog.product(r.getProductId());
                if (!product.isActive() || !catalog.category(product.getDomain().getCategory().getId()).isActive()) { conflict("Product/category is inactive"); }
                Inspection i=inventory.latestInspection(requestId).orElseThrow(()->new AccountException(AccountException.Kind.CONFLICT,"An accepted intake inspection is required"));
                replayInspection(model,i); model.approve(manager,clock.instant()); evidence=i.getId();
            } else { model.reject(manager,reason); }
            inventory.transition(r,model.getStatus(),actorId,reason.strip(),evidence,clock.instant()); return r.getId();
        });
        return request(actorId,result);
    }
    public Request cancel(String actorId,String id,String reason,String key) {
        String result=mutate(actorId,"P06_CANCEL",key,hash(id,reason),()->{
            Request r=inventory.request(Checks.id(id));
            if (!(actor(actorId) instanceof Customer) || !actorId.equals(r.getOwnerId())) { forbidden(); }
        },()->{
            Request r=inventory.request(id);
            if (reason==null || reason.isBlank() || reason.length()>254) { throw new IllegalArgumentException("Cancellation reason is required"); }
            if (r.getStatus()!=RequestStatus.SUBMITTED && r.getStatus()!=RequestStatus.APPROVED) { conflict("Request cannot be cancelled"); }
            StorageRequest model=r.getStatus()==RequestStatus.APPROVED ? approvedModel(r) : submittedModel(r);
            model.cancel((Customer)actor(actorId)); inventory.transition(r,model.getStatus(),actorId,reason.strip(),null,clock.instant()); return id;
        });
        return request(actorId,result);
    }
    private StorageRate rateAt(String unit,Instant at) {
        StorageRate selected=null;
        for (StorageRate rate:catalog.rates(unit)) {
            if (!rate.getEffectiveFrom().isAfter(at) && (selected==null || rate.getEffectiveFrom().isAfter(selected.getEffectiveFrom()))) { selected=rate; }
        }
        if (selected==null) { conflict("No effective storage rate is configured"); }
        return selected;
    }
    private List<String> reasons(Request r,CatalogData.Unit unit,BigDecimal quantity,Instant at) {
        List<String> reasons=new ArrayList<>();
        var product=catalog.product(r.getProductId());
        if (!catalog.warehouse(r.getWarehouseId()).isActive()) { reasons.add("WAREHOUSE_INACTIVE"); }
        if (!product.isActive() || !catalog.category(product.getDomain().getCategory().getId()).isActive()) { reasons.add("PRODUCT_INACTIVE"); }
        if (!unit.isActive()) { reasons.add("UNIT_INACTIVE"); }
        if (!Objects.equals(unit.getWarehouseId(),r.getWarehouseId())) { reasons.add("WRONG_WAREHOUSE"); }
        var booking=bookings.plan(r.getId());
        StorageType preferred=booking.isEmpty()?r.getPreferredStorageType():bookingTerms(booking).type();
        if (preferred!=null && preferred!=unit.getDomain().getStorageType()) { reasons.add("PREFERRED_TYPE_MISMATCH"); }
        if (!unit.getDomain().isCompatible(product.getDomain())) { reasons.add("INCOMPATIBLE_STORAGE"); }
        if (unit.getOccupiedKg().add(quantity).compareTo(unit.getDomain().getCapacityKg())>0) { reasons.add("INSUFFICIENT_CAPACITY"); }
        try { rateAt(unit.getDomain().getId(),at); } catch (AccountException error) { reasons.add("NO_EFFECTIVE_RATE"); }
        return reasons;
    }
    public Map<String,Object> allocations(String actorId,String id) {
        return transactions.execute(status->{
            Request r=inventory.request(Checks.id(id)); operator(actorId,r,Operation.INSPECT);
            if (r.getStatus()!=RequestStatus.APPROVED) { conflict("Allocation suggestions require an approved request"); }
            Inspection i=inventory.latestInspection(id).orElseThrow();
            List<StorageUnit> units=new ArrayList<>(catalog.warehouse(r.getWarehouseId()).getDomain().getUnits());
            units.sort(Comparator.comparing(StorageUnit::getId)); List<Map<String,Object>> result=new ArrayList<>();
            for (StorageUnit model:units) {
                CatalogData.Unit unit=catalog.unit(model.getId()); List<String> why=reasons(r,unit,i.getReceivedKg(),clock.instant());
                if (!i.isAccepted()) { why.add("RECEIPT_REJECTED"); }
                result.add(Map.of("unitId",model.getId(),"eligible",why.isEmpty(),"reasons",why,"availableCapacityKg",
                        model.getCapacityKg().subtract(unit.getOccupiedKg()).toPlainString()));
            }
            Map<String,Object> out=new LinkedHashMap<>(); out.put("items",result);
            String suggestion=null;
            for (Map<String,Object> item:result) { if (Boolean.TRUE.equals(item.get("eligible"))) { suggestion=(String)item.get("unitId"); break; } }
            out.put("suggestedUnitId",suggestion);
            out.put("reason",result.isEmpty() ? "NO_UNITS_CONFIGURED" : suggestion==null ? "NO_ELIGIBLE_UNITS" : "ELIGIBLE_UNITS_AVAILABLE");
            out.put("reservationCreated",false); return out; // Deterministic UUID order; no AI or allocation side effect.
        });
    }
    public Batch completeDeposit(String actorId,String requestId,String unitId,BigDecimal acceptedKg,BigDecimal cost,LocalDate expiry,String key) {
        String result=mutate(actorId,"P06_DEPOSIT",key,hash(requestId,unitId,acceptedKg,cost,expiry),()->operator(actorId,inventory.request(Checks.id(requestId)),Operation.DEPOSIT),()->{
            Request r=inventory.request(requestId); User receiver=operator(actorId,r,Operation.DEPOSIT);
            if (users.findById(r.getOwnerId()).orElseThrow().getUser().getStatus()!=AccountStatus.ACTIVE) { conflict("Customer account is inactive"); }
            StorageRequest model=approvedModel(r);
            Inspection receipt=inventory.latestInspection(requestId).orElseThrow();
            if (!receipt.isAccepted() || receipt.getCondition()==ProductCondition.SPOILED || receipt.getReceivedKg().compareTo(Checks.quantity(acceptedKg))!=0) { conflict("Deposit quantity must match the latest accepted physical receipt"); }
            CatalogData.Unit unit=catalog.unit(Checks.id(unitId)); List<String> why=reasons(r,unit,acceptedKg,clock.instant());
            if (!why.isEmpty()) { conflict("Allocation unavailable: "+String.join(", ",why)); }
            model.getWarehouse().assignStaff(receiver);
            StorageUnit destination=null;
            for (StorageUnit candidate:model.getWarehouse().getUnits()) { if (candidate.getId().equals(unitId)) { destination=candidate; } }
            if (destination==null) { conflict("Storage unit is not attached to requested warehouse"); }
            destination.checkCapacity(unit.getOccupiedKg(),acceptedKg); // Same core capacity behavior, with authoritative DB occupancy.
            StorageRate rate=rateAt(unitId,clock.instant()); destination.registerRate(rate);
            var booking = bookings.plan(requestId);
            if (!booking.isEmpty() && !"RECEIPT".equals(receipt.getStage())) conflict("Confirm physical receiving first");
            if (!booking.isEmpty() && !unitId.equals(booking.get("allocatedUnitId"))) conflict("Deposit must use the selected storage unit");
            String source = (String)booking.get("sourceStockId");
            BigDecimal lotCost = cost;
            if (source!=null) {
                var transfer=bookings.transferCost(requestId,source,r.getOwnerId(),r.getProductId(),actorId,acceptedKg,clock.instant());
                lotCost=transfer.cost();
                booking.put("costsComplete",transfer.complete());
            }
            StockDeposit deposit=new StockDeposit(UUID.randomUUID().toString(),model,acceptedKg,lotCost,receiver,clock.instant());
            StorageBatch batch=new InventoryService(new BillingService()).deposit(UUID.randomUUID().toString(),deposit,destination,expiry);
            inventory.insertBatch(batch,receipt.getId());
            inventory.transition(r,model.getStatus(),actorId,"Physical deposit completed",null,clock.instant());
            if (!booking.isEmpty()) {
                LocalDate stored = clock.instant().atZone(BookingTerms.DHAKA).toLocalDate();
                booking.put("batchId",batch.getId());
                booking.put("storedOn",stored.toString());
                booking.put("collectionOn",stored.plusDays(bookingTerms(booking).days()).toString());
                booking.put("actualRateId",rate.getId());
                bookings.save(requestId,source,0,"STORED",booking);
                bookings.event(requestId,actorId,"BOOKING_STORED",clock.instant(),Map.of("quantityKg",acceptedKg.toPlainString(),"collectionOn",booking.get("collectionOn")));
            }
            return batch.getId();
        });
        return batch(actorId,result);
    }
    public StorageRate snapshot(String actorId,Batch batch) {
        batch(actorId,batch.getId());
        for (StorageRate rate:catalog.rates(batch.getUnitId())) { if (rate.getId().equals(batch.getRateId())) { return rate; } }
        throw new IllegalStateException("Retained rate snapshot missing");
    }
}
