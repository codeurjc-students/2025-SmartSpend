-- Meta de ahorro mensual opcional del usuario (NULL = sin meta)
ALTER TABLE users ADD COLUMN monthly_savings_goal DECIMAL(10,2) NULL;
