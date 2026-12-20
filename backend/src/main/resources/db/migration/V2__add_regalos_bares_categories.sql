-- Nuevas categorías por defecto de gasto. "Regalos" de ingreso ya existe (la crea el DataLoader).
INSERT INTO categories (name, color, icon, type, is_default, user_id)
SELECT 'Regalos', '#e91e63', '🎁', 'EXPENSE', TRUE, NULL
WHERE NOT EXISTS (
  SELECT 1 FROM categories
  WHERE name = 'Regalos' AND type = 'EXPENSE' AND is_default = TRUE
);

INSERT INTO categories (name, color, icon, type, is_default, user_id)
SELECT 'Bares', '#d35400', '🍻', 'EXPENSE', TRUE, NULL
WHERE NOT EXISTS (
  SELECT 1 FROM categories
  WHERE name = 'Bares' AND type = 'EXPENSE' AND is_default = TRUE
);
