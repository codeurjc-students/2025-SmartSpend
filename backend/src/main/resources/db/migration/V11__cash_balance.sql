-- Efectivo por cuenta: saldo en efectivo (cartera) junto al saldo del banco
ALTER TABLE bank_accounts ADD COLUMN cash_balance DECIMAL(38,2) NOT NULL DEFAULT 0;

-- Movimientos pagados/cobrados en efectivo y movimientos técnicos
-- (retirada de cajero, ingreso de efectivo en el banco, ajuste de saldo)
ALTER TABLE transactions ADD COLUMN paid_with_cash BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE transactions ADD COLUMN special_type VARCHAR(30) NULL;

-- Categorías internas (no aparecen en los desplegables ni en las estadísticas)
INSERT INTO categories (name, color, icon, type, is_default, user_id)
SELECT 'Efectivo', '#64748b', '💵', 'EXPENSE', true, NULL
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE name = 'Efectivo' AND type = 'EXPENSE' AND is_default = true);

INSERT INTO categories (name, color, icon, type, is_default, user_id)
SELECT 'Efectivo', '#64748b', '💵', 'INCOME', true, NULL
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE name = 'Efectivo' AND type = 'INCOME' AND is_default = true);

INSERT INTO categories (name, color, icon, type, is_default, user_id)
SELECT 'Ajuste de saldo', '#94a3b8', '⚖️', 'EXPENSE', true, NULL
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE name = 'Ajuste de saldo' AND type = 'EXPENSE' AND is_default = true);

INSERT INTO categories (name, color, icon, type, is_default, user_id)
SELECT 'Ajuste de saldo', '#94a3b8', '⚖️', 'INCOME', true, NULL
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE name = 'Ajuste de saldo' AND type = 'INCOME' AND is_default = true);
