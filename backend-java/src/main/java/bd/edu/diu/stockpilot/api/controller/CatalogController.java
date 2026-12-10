package bd.edu.diu.stockpilot.api.controller;

import bd.edu.diu.stockpilot.api.dto.*;
import bd.edu.diu.stockpilot.api.dto.CatalogResponses.*;
import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.application.catalog.CatalogData.*;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.security.AccountPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import java.net.URI;
import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {
    private final CatalogService service;
    private final Clock clock;
    public CatalogController(CatalogService service,Clock clock) { this.service=service; this.clock=clock; }
    private CatalogFilter filter(AccountPrincipal p,String q,String categoryId,String warehouseId,StorageType type,Boolean active,int page,int size,String sort) {
        return service.filter(p.getUserId(),q,categoryId,warehouseId,type,active,page,size,sort);
    }

    @GetMapping("/product-categories/{id}")
    public Resource category(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id) {
        Category item=service.category(principal.getUserId(),id); return CatalogResponses.category(item);
    }
    @GetMapping("/product-categories")
    public Page categories(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(defaultValue="") String q,@RequestParam(required=false) String categoryId,
            @RequestParam(required=false) String warehouseId,@RequestParam(required=false) StorageType storageType,
            @RequestParam(required=false) Boolean active,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="name") String sort) {
        CatalogPage<Category> result=service.categories(principal.getUserId(),filter(principal,q,categoryId,warehouseId,storageType,active,page,size,sort));
        List<Resource> items=new ArrayList<>();
        for (Category item:result.getItems()) { items.add(CatalogResponses.category(item)); }
        return new Page(result,items);
    }
    @PostMapping(value="/product-categories",consumes="application/json")
    public ResponseEntity<Resource> createCategory(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CatalogRequests.Category body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        Category item=service.saveCategory(principal.getUserId(),null,body.getName(),body.getDescription(),body.getActive(),key);
        return ResponseEntity.created(URI.create("/api/v1/product-categories/"+item.getDomain().getId())).body(CatalogResponses.category(item));
    }
    @PutMapping(value="/product-categories/{id}",consumes="application/json")
    public Resource updateCategory(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Category body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        Category item=service.saveCategory(principal.getUserId(),id,body.getName(),body.getDescription(),body.getActive(),key); return CatalogResponses.category(item);
    }
    @PostMapping(value="/product-categories/{id}/status",consumes="application/json")
    public Resource categoryStatus(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Status body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        service.status(principal.getUserId(),"category",id,body.getActive(),key);
        Category item=service.category(principal.getUserId(),id); return CatalogResponses.category(item);
    }

    @GetMapping("/products/{id}")
    public Resource product(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id) {
        ProductItem item=service.product(principal.getUserId(),id); return CatalogResponses.product(item);
    }
    @GetMapping("/products")
    public Page products(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(defaultValue="") String q,@RequestParam(required=false) String categoryId,
            @RequestParam(required=false) String warehouseId,@RequestParam(required=false) StorageType storageType,
            @RequestParam(required=false) Boolean active,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="name") String sort) {
        CatalogPage<ProductItem> result=service.products(principal.getUserId(),filter(principal,q,categoryId,warehouseId,storageType,active,page,size,sort));
        List<Resource> items=new ArrayList<>();
        for (ProductItem item:result.getItems()) { items.add(CatalogResponses.product(item)); }
        return new Page(result,items);
    }
    @PostMapping(value="/products",consumes="application/json")
    public ResponseEntity<Resource> createProductItem(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CatalogRequests.ProductItem body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        ProductItem item=service.saveProduct(principal.getUserId(),null,body.getName(),body.getCategoryId(),body.getDescription(),body.getMeasurementUnit(),body.getShelfLifeDays(),body.getMinimumCelsius(),body.getMaximumCelsius(),body.getRequiresAirflow(),body.getAllowedStorageTypes(),body.getActive(),key);
        return ResponseEntity.created(URI.create("/api/v1/products/"+item.getDomain().getId())).body(CatalogResponses.product(item));
    }
    @PutMapping(value="/products/{id}",consumes="application/json")
    public Resource updateProductItem(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.ProductItem body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        ProductItem item=service.saveProduct(principal.getUserId(),id,body.getName(),body.getCategoryId(),body.getDescription(),body.getMeasurementUnit(),body.getShelfLifeDays(),body.getMinimumCelsius(),body.getMaximumCelsius(),body.getRequiresAirflow(),body.getAllowedStorageTypes(),body.getActive(),key); return CatalogResponses.product(item);
    }
    @PostMapping(value="/products/{id}/status",consumes="application/json")
    public Resource productStatus(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Status body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        service.status(principal.getUserId(),"product",id,body.getActive(),key);
        ProductItem item=service.product(principal.getUserId(),id); return CatalogResponses.product(item);
    }

    @GetMapping("/warehouses/{id}")
    public Resource warehouse(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id) {
        Facility item=service.warehouse(principal.getUserId(),id); return CatalogResponses.warehouse(item,service.occupiedWarehouse(item),service.allocatableWarehouse(item));
    }
    @GetMapping("/warehouses")
    public Page warehouses(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(defaultValue="") String q,@RequestParam(required=false) String categoryId,
            @RequestParam(required=false) String warehouseId,@RequestParam(required=false) StorageType storageType,
            @RequestParam(required=false) Boolean active,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="name") String sort) {
        CatalogPage<Facility> result=service.warehouses(principal.getUserId(),filter(principal,q,categoryId,warehouseId,storageType,active,page,size,sort));
        List<Resource> items=new ArrayList<>();
        for (Facility item:result.getItems()) { items.add(CatalogResponses.warehouse(item,service.occupiedWarehouse(item),service.allocatableWarehouse(item))); }
        return new Page(result,items);
    }
    @PostMapping(value="/warehouses",consumes="application/json")
    public ResponseEntity<Resource> createFacility(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CatalogRequests.Facility body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        Facility item=service.saveWarehouse(principal.getUserId(),null,body.getOperatorId(),body.getName(),body.getLocation(),body.getDescription(),body.getActive(),key);
        return ResponseEntity.created(URI.create("/api/v1/warehouses/"+item.getDomain().getId())).body(CatalogResponses.warehouse(item,service.occupiedWarehouse(item),service.allocatableWarehouse(item)));
    }
    @PutMapping(value="/warehouses/{id}",consumes="application/json")
    public Resource updateFacility(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Facility body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        Facility item=service.saveWarehouse(principal.getUserId(),id,body.getOperatorId(),body.getName(),body.getLocation(),body.getDescription(),body.getActive(),key); return CatalogResponses.warehouse(item,service.occupiedWarehouse(item),service.allocatableWarehouse(item));
    }
    @PostMapping(value="/warehouses/{id}/status",consumes="application/json")
    public Resource warehouseStatus(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Status body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        service.status(principal.getUserId(),"warehouse",id,body.getActive(),key);
        Facility item=service.warehouse(principal.getUserId(),id); return CatalogResponses.warehouse(item,service.occupiedWarehouse(item),service.allocatableWarehouse(item));
    }

    @GetMapping("/storage-units/{id}")
    public Resource unit(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id) {
        Unit item=service.unit(principal.getUserId(),id); return CatalogResponses.unit(item);
    }
    @GetMapping("/storage-units")
    public Page units(@AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(defaultValue="") String q,@RequestParam(required=false) String categoryId,
            @RequestParam(required=false) String warehouseId,@RequestParam(required=false) StorageType storageType,
            @RequestParam(required=false) Boolean active,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="name") String sort) {
        CatalogPage<Unit> result=service.units(principal.getUserId(),filter(principal,q,categoryId,warehouseId,storageType,active,page,size,sort));
        List<Resource> items=new ArrayList<>();
        for (Unit item:result.getItems()) { items.add(CatalogResponses.unit(item)); }
        return new Page(result,items);
    }
    @PostMapping(value="/storage-units",consumes="application/json")
    public ResponseEntity<Resource> createUnit(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CatalogRequests.Unit body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        Unit item=service.saveUnit(principal.getUserId(),null,body.getCode(),body.getStorageType(),body.getCapacityKg(),body.getWarehouseId(),body.getMinimumCelsius(),body.getMaximumCelsius(),body.getHasAirflow(),body.getActive(),key);
        return ResponseEntity.created(URI.create("/api/v1/storage-units/"+item.getDomain().getId())).body(CatalogResponses.unit(item));
    }
    @PutMapping(value="/storage-units/{id}",consumes="application/json")
    public Resource updateUnit(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Unit body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        Unit item=service.saveUnit(principal.getUserId(),id,body.getCode(),body.getStorageType(),body.getCapacityKg(),body.getWarehouseId(),body.getMinimumCelsius(),body.getMaximumCelsius(),body.getHasAirflow(),body.getActive(),key); return CatalogResponses.unit(item);
    }
    @PostMapping(value="/storage-units/{id}/status",consumes="application/json")
    public Resource unitStatus(@AuthenticationPrincipal AccountPrincipal principal,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Status body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        service.status(principal.getUserId(),"unit",id,body.getActive(),key);
        Unit item=service.unit(principal.getUserId(),id); return CatalogResponses.unit(item);
    }

    @PostMapping(value="/warehouses/{id}/assignments",consumes="application/json")
    public ResponseEntity<Void> assignStaff(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.StaffAssignment body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        service.assignUser(p.getUserId(),id,body.getUserId(),true,key); return ResponseEntity.noContent().build();
    }
    @DeleteMapping("/warehouses/{id}/assignments/{userId}")
    public ResponseEntity<Void> revokeStaff(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@PathVariable String userId,
            @RequestHeader(value="Idempotency-Key",required=false) String key) {
        service.assignUser(p.getUserId(),id,userId,false,key); return ResponseEntity.noContent().build();
    }
    @GetMapping("/warehouses/{id}/storage-units")
    public Page warehouseUnits(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        service.warehouse(p.getUserId(),id);
        return units(p,"",null,id,null,null,page,size,"code");
    }
    @GetMapping("/warehouses/{id}/capacity")
    public Resource warehouseCapacity(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return warehouse(p,id); }
    @PostMapping(value="/storage-units/{id}/assignment",consumes="application/json")
    public Resource assignUnit(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Assignment body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        return CatalogResponses.unit(service.assignUnit(p.getUserId(),id,body.getWarehouseId(),key));
    }
    @GetMapping("/storage-units/{id}/capacity")
    public Resource unitCapacity(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) { return unit(p,id); }
    @GetMapping("/storage-units/{id}/compatibility")
    public Resource compatibility(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestParam String productId) {
        ProductItem product=service.product(p.getUserId(),productId); Unit unit=service.unit(p.getUserId(),id);
        boolean warehouseActive=unit.getWarehouseId()==null || service.warehouse(p.getUserId(),unit.getWarehouseId()).isActive();
        return CatalogResponses.compatibility(service.compatible(p.getUserId(),productId,id),product,unit,warehouseActive);
    }
    @GetMapping("/storage-units/{id}/rates")
    public List<Resource> rates(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id) {
        Unit unit=service.unit(p.getUserId(),id); List<Resource> result=new ArrayList<>();
        for (bd.edu.diu.stockpilot.domain.billing.StorageRate rate:service.rates(p.getUserId(),id)) { result.add(CatalogResponses.rate(rate,unit.getDomain())); }
        return result;
    }
    @GetMapping("/storage-units/{id}/rates/current")
    public Resource currentRate(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,@RequestParam(required=false) Instant at) {
        Unit unit=service.unit(p.getUserId(),id);
        return CatalogResponses.rate(service.currentRate(p.getUserId(),id,at==null ? clock.instant() : at),unit.getDomain());
    }
    @PostMapping(value="/storage-units/{id}/rates",consumes="application/json")
    public ResponseEntity<Resource> createRate(@AuthenticationPrincipal AccountPrincipal p,@PathVariable String id,
            @Valid @RequestBody CatalogRequests.Rate body,@RequestHeader(value="Idempotency-Key",required=false) String key) {
        bd.edu.diu.stockpilot.domain.billing.StorageRate rate=service.addRate(p.getUserId(),id,body.getEffectiveFrom(),body.getPeriod(),body.getBaseRate(),body.getEnergyRate(),body.getVentilationRate(),key);
        Unit unit=service.unit(p.getUserId(),id);
        return ResponseEntity.created(URI.create("/api/v1/storage-units/"+id+"/rates")).body(CatalogResponses.rate(rate,unit.getDomain()));
    }
}
