-- Migração inicial (baseline).
--
-- Ainda não há tabelas: o modelo de domínio será criado nas próximas fases,
-- cada mudança em uma nova migração (V2__..., V3__...).
--
-- Regra de ouro do Flyway: uma migração já aplicada NUNCA é editada.
-- Para corrigir algo, crie uma nova migração.

CREATE SCHEMA IF NOT EXISTS public;
