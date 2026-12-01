-- Presupuestos mensuales del usuario (cubren todas sus cuentas y se aplican a todos los meses).
--  * category_id con valor  -> límite de gasto de esa categoría
--  * category_id NULL       -> límite total de gasto mensual (como máximo uno por usuario, se valida en BudgetService)
CREATE TABLE IF NOT EXISTS budgets (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    user_id      BIGINT        NOT NULL,
    category_id  BIGINT        NULL,
    amount       DECIMAL(10,2) NOT NULL,
    created_at   DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_budgets_user_category UNIQUE (user_id, category_id),
    CONSTRAINT fk_budgets_user     FOREIGN KEY (user_id)     REFERENCES users (user_id),
    CONSTRAINT fk_budgets_category FOREIGN KEY (category_id) REFERENCES categories (id)
);
