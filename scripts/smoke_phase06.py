"""Isolated Phase06 packaged-server smoke. No real credentials or production databases."""
from pathlib import Path
import json
import secrets
import socket
import subprocess
import time
import uuid
from datetime import datetime, timedelta, timezone
from smoke_phase04 import Client

ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / "backend-java"


def main():
    jar = BACKEND / "target/stockpilot-core-0.3.0-SNAPSHOT-server.jar"
    if not jar.exists():
        raise RuntimeError("Run scripts/Test-JavaCore.ps1 -Clean first")
    output = BACKEND / "target/phase06-smoke" / str(uuid.uuid4())
    output.mkdir(parents=True)
    temporary = BACKEND / ".maven/tmp"
    temporary.mkdir(parents=True, exist_ok=True)
    database = output / "inventory.sqlite3"
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        port = listener.getsockname()[1]
    arguments = ["java", "-Dorg.sqlite.tmpdir=" + str(temporary), "-jar", str(jar),
                 "--spring.profiles.active=dev", "--server.address=127.0.0.1", "--server.port=" + str(port),
                 "--stockpilot.database.path=" + str(database)]
    flags = getattr(subprocess, "CREATE_NO_WINDOW", 0)
    password = secrets.token_urlsafe(24)
    steps = []
    with (output / "bootstrap.log").open("w", encoding="utf-8") as log:
        result = subprocess.run(arguments + ["--stockpilot.command=bootstrap-admin", "--stockpilot.bootstrap.enabled=true",
                                "--stockpilot.bootstrap.stdin=true"],
                                input="catalog-admin@example.invalid\nSynthetic catalog administrator\n" + password + "\n",
                                text=True, encoding="utf-8", stdout=log, stderr=subprocess.STDOUT,
                                cwd=BACKEND, creationflags=flags, timeout=60)
    if result.returncode:
        raise RuntimeError("Bootstrap failed; inspect " + str(output / "bootstrap.log"))
    with (output / "server.log").open("w", encoding="utf-8") as log:
        process = subprocess.Popen(arguments, stdout=log, stderr=subprocess.STDOUT, cwd=BACKEND, creationflags=flags)
        try:
            base = f"http://127.0.0.1:{port}/api/v1"
            admin = Client(base)
            deadline = time.monotonic() + 45
            while True:
                if process.poll() is not None:
                    raise RuntimeError("Server exited; inspect " + str(output / "server.log"))
                try:
                    admin.call("GET", "/health", 200)
                    break
                except (OSError, RuntimeError):
                    if time.monotonic() >= deadline:
                        raise RuntimeError("Startup timed out")
                    time.sleep(0.3)
            admin.login("catalog-admin@example.invalid", password)
            steps.append("Packaged server startup, health and administrator login: 200")
            manager_user = admin.call("POST", "/users", 201, {"email": "catalog-manager@example.invalid",
                         "password": password, "displayName": "Synthetic manager", "role": "WAREHOUSE_MANAGER"})
            category = admin.call("POST", "/product-categories", 201,
                         {"name": "Synthetic smoke category", "description": "Synthetic configuration", "active": True})
            product = admin.call("POST", "/products", 201,
                         {"name": "Synthetic smoke crop", "categoryId": category["id"], "description": "Unverified synthetic requirements",
                          "measurementUnit": "KG", "shelfLifeDays": 20, "minimumCelsius": "0.00", "maximumCelsius": "30.00",
                          "requiresAirflow": False, "allowedStorageTypes": ["GENERAL"], "active": True})
            warehouse = admin.call("POST", "/warehouses", 201,
                         {"operatorId": manager_user["id"], "name": "Synthetic smoke facility", "location": "Synthetic location",
                          "description": "Synthetic configuration", "active": True})
            unit = admin.call("POST", "/storage-units", 201,
                         {"code": "SYNTHETIC-SMOKE", "storageType": "GENERAL", "warehouseId": warehouse["id"],
                          "capacityKg": "1000.000", "minimumCelsius": "5.00", "maximumCelsius": "10.00",
                          "hasAirflow": False, "active": True})
            steps.append("Category, product, warehouse and GeneralStorage creation: 201")
            capacity = admin.call("GET", "/warehouses/" + warehouse["id"] + "/capacity", 200)
            assert capacity["capacityKg"] == "1000.000" and capacity["occupiedCapacityKg"] == "0.000"
            compatibility = admin.call("GET", "/storage-units/" + unit["id"] + "/compatibility?productId=" + product["id"], 200)
            assert compatibility["compatible"] and not compatibility["allocationPerformed"]
            steps.append("Real empty capacity and polymorphic compatibility: 200, no stock allocation")
            manager = Client(base)
            manager.login("catalog-manager@example.invalid", password)
            effective = (datetime.now(timezone.utc) + timedelta(seconds=2)).replace(microsecond=0).isoformat().replace("+00:00", "Z")
            manager.call("POST", "/storage-units/" + unit["id"] + "/rates", 201,
                         {"effectiveFrom": effective, "period": "DAILY", "baseRate": "0.100001",
                          "energyRate": "0.020000", "ventilationRate": "0.030000"})
            rate = admin.call("GET", "/storage-units/" + unit["id"] + "/rates/current?at=" + effective, 200)
            assert rate["effectiveRate"] == "0.100001"
            manager.call("POST", "/product-categories", 403, {"name": "Denied fixture", "active": True})
            steps.append("Assigned-manager rate creation: 201; rate query: 200; infrastructure modification: 403")
            # Preserve the domain-required preapproval intake; reconfirm physical receipt afterward.
            local_day = datetime.now(timezone(timedelta(hours=6))).date()
            customer = Client(base)
            customer.csrf()
            owner = customer.call("POST", "/auth/register", 201,
                        {"email": "inventory-owner@example.invalid", "password": password,
                         "displayName": "Synthetic inventory owner", "role": "FARMER",
                         "phone": "Synthetic", "address": "Synthetic"})
            admin.call("POST", "/users/" + owner["id"] + "/status", 200,
                       {"status": "ACTIVE", "reason": "Synthetic smoke activation"})
            customer.login("inventory-owner@example.invalid", password)
            request = customer.call("POST", "/storage-requests", 201,
                        {"productId": product["id"], "warehouseId": warehouse["id"], "quantityKg": "500.000",
                         "harvestOn": str(local_day - timedelta(days=1)), "ownProduce": True,
                         "notes": "Synthetic stock request", "estimatedInitialCostBdt": "1200.00"})
            inspection_path = "/storage-requests/" + request["id"] + "/inspections"
            inspection = {"receivedKg": "480.125", "condition": "GOOD", "accepted": True,
                          "temperatureCelsius": "8.00", "notes": "Synthetic measured receipt"}
            manager.call("POST", inspection_path, 201, inspection)
            manager.call("POST", "/storage-requests/" + request["id"] + "/decision", 200,
                         {"approve": True, "reason": "Synthetic approval after intake"})
            manager.call("POST", inspection_path, 201, inspection)
            steps.append("Customer request: 201; preapproval inspection: 201; approval: 200; receiving confirmation: 201")
            delay = (datetime.fromisoformat(effective.replace("Z", "+00:00")) - datetime.now(timezone.utc)).total_seconds()
            if delay > 0:
                time.sleep(delay + 0.1)
            allocations = manager.call("GET", "/storage-requests/" + request["id"] + "/allocations", 200)
            assert any(item["unitId"] == unit["id"] and item["eligible"] for item in allocations["items"])
            deposit_body = {"requestId": request["id"], "unitId": unit["id"], "acceptedKg": "480.125",
                            "initialCostBdt": "1152.30", "expiresOn": str(local_day + timedelta(days=10))}
            batch = manager.call("POST", "/deposits", 201, deposit_body)
            assert batch["ownerId"] == owner["id"] and batch["remainingQuantityKg"] == "480.125"
            assert batch["billedUntil"] == batch["depositedAt"]
            customer.call("GET", "/batches/" + batch["id"], 200)
            movements = customer.call("GET", "/batches/" + batch["id"] + "/movements", 200)
            assert movements["total"] == 1 and movements["items"][0]["quantityKg"] == "480.125"
            totals = customer.call("GET", "/inventory/summary?group=total", 200)
            assert totals[0]["quantityKg"] == "480.125"
            capacity = admin.call("GET", "/storage-units/" + unit["id"] + "/capacity", 200)
            assert capacity["occupiedCapacityKg"] == "480.125" and capacity["availableCapacityKg"] == "519.875"
            manager.call("POST", "/deposits", 409, deposit_body)
            steps.append("Allocation: 200; deposit: 201; owned inventory/movement/totals: 200; occupancy480.125kg; available519.875kg; duplicate: 409")
            stranger = Client(base)
            stranger.csrf()
            other = stranger.call("POST", "/auth/register", 201,
                        {"email": "inventory-stranger@example.invalid", "password": password,
                         "displayName": "Synthetic unrelated owner", "role": "TRADER", "phone": "Synthetic", "address": "Synthetic"})
            admin.call("POST", "/users/" + other["id"] + "/status", 200,
                       {"status": "ACTIVE", "reason": "Synthetic smoke activation"})
            stranger.login("inventory-stranger@example.invalid", password)
            stranger.call("GET", "/batches/" + batch["id"], 404)
            steps.append("Cross-customer inventory denied: 404; no stock merged or assigned to warehouse operator")
            stranger.call("POST", "/auth/logout", 204)
            customer.call("POST", "/auth/logout", 204)
            manager.call("POST", "/auth/logout", 204)
            admin.call("POST", "/auth/logout", 204)
            steps.append("Session logout: 204")
        finally:
            process.terminate()
            try:
                process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=10)
    result = {"status": "PASS", "database": str(database), "steps": steps,
              "credentials": "synthetic, generated privately; never printed"}
    (output / "result.json").write_text(json.dumps(result, indent=2), encoding="utf-8")
    print("\n".join(steps))
    print("PASS. Local diagnostic directory: " + str(output))


if __name__ == "__main__":
    main()
