export type Role =
  | "SYSTEM_ADMIN"
  | "WAREHOUSE_MANAGER"
  | "WAREHOUSE_STAFF"
  | "FARMER"
  | "TRADER"
  | "MARKET_REPRESENTATIVE"
  | "MARKET_ADMIN";
export interface User {
  id: string;
  email: string;
  displayName: string;
  role: Role;
  status: "ACTIVE" | "PENDING" | "SUSPENDED";
  phone: string | null;
  address: string | null;
}
export type Decimal = string;
export type Value =
  string | number | boolean | null | Value[] | { [key: string]: Value };
export interface Entity {
  [key: string]: unknown;
  id?: string;
  name?: string;
  status?: string;
}
export interface Page<T = Entity> {
  items: T[];
  page: number;
  size: number;
  total: number;
}
export interface ApiProblem {
  code: string;
  message: string;
  fieldErrors?: Record<string, string>;
  correlationId?: string;
}
export interface Batch extends Entity {
  id: string;
  productId: string;
  warehouseId: string;
  unitId: string;
  remainingQuantityKg: Decimal;
  originalQuantityKg: Decimal;
  version: number;
  expiresOn: string;
}
export interface Invoice extends Entity {
  id: string;
  ownerId: string;
  warehouseId: string;
  currency: "BDT";
  totalBdt: Decimal;
  paidBdt: Decimal;
  outstandingBdt: Decimal;
  items: Entity[];
  payments: Entity[];
}
export interface Recommendation extends Entity {
  id: string;
  action: string;
  origin: string;
  provider_status: string;
  explanation: string;
  isCurrent: boolean;
  financialScenarios: Record<string, Entity>;
}
