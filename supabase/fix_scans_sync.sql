-- ============================================================
-- Run this once in Supabase Dashboard -> SQL Editor -> Run
-- Fixes scan sync & restore for Google Sign-In & Backblaze B2 URLs
-- ============================================================

alter table public.scans
  drop constraint if exists scans_user_id_fkey;

alter table public.scans
  alter column user_id type text using user_id::text;

alter table public.scans
  alter column user_id set default 'guest';

alter table public.scans
  alter column image_url set default '';

create index if not exists idx_scans_user_id_created
  on public.scans (user_id, created_at desc);
