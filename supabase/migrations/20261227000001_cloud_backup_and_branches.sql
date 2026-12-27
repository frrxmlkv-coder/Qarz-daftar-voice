-- Qarz Daftar Pro – bulut qismi (7-bosqich).
-- Ikki vazifa:
--   1) Shifrlangan zaxira fayllari: fayl telefonda egasining paroli bilan shifrlanadi, server uni o'qiy olmaydi.
--   2) Filiallar: har bir filial telefoni kunlik hisobotini yuboradi, egasi hammasini ko'radi.
-- Telefonlarning asosiy bazasi o'zida qoladi; server faqat zaxira va hisobot uchun.
-- Har bir jadvalda RLS yoqilgan: foydalanuvchi faqat o'z biznesi ma'lumotini ko'radi.

-- ===== Biznes va a'zolar =====
create table public.businesses (
  id uuid primary key default gen_random_uuid(),
  name text not null check (length(trim(name)) between 1 and 100),
  owner_id uuid not null references auth.users(id) on delete cascade,
  created_at timestamptz not null default now()
);

create table public.branches (
  id uuid primary key default gen_random_uuid(),
  business_id uuid not null references public.businesses(id) on delete cascade,
  name text not null check (length(trim(name)) between 1 and 100),
  created_at timestamptz not null default now(),
  unique (business_id, name)
);

-- role: owner – egasi (hamma filialni ko'radi); branch – filial telefoni (faqat o'z hisobotini yozadi)
create table public.business_members (
  business_id uuid not null references public.businesses(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  role text not null check (role in ('owner', 'branch')),
  branch_id uuid references public.branches(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (business_id, user_id),
  check ((role = 'owner') = (branch_id is null))
);
create index on public.business_members (user_id);

-- Filialni ulash kodi: egasi yaratadi, filial telefoni kiritadi. Bir martalik, 24 soat amal qiladi.
create table public.branch_invites (
  code text primary key check (code ~ '^[A-Z0-9]{8}$'),
  branch_id uuid not null references public.branches(id) on delete cascade,
  created_by uuid not null references auth.users(id) on delete cascade,
  expires_at timestamptz not null default now() + interval '24 hours',
  used_by uuid references auth.users(id),
  used_at timestamptz
);

-- ===== Kunlik filial hisoboti =====
-- payload – telefondan yuboriladigan jamlanma (savdo, foyda, kassa, qarz, ombor qiymati). Shaxsiy ma'lumot (mijoz ismi, telefon) yuborilmaydi.
create table public.branch_reports (
  branch_id uuid not null references public.branches(id) on delete cascade,
  business_id uuid not null references public.businesses(id) on delete cascade,
  day date not null,
  payload jsonb not null check (jsonb_typeof(payload) = 'object' and pg_column_size(payload) < 65536),
  app_version text,
  updated_at timestamptz not null default now(),
  primary key (branch_id, day)
);
create index on public.branch_reports (business_id, day desc);

-- ===== Yordamchi funksiyalar (RLS ichida rekursiyasiz ishlatish uchun) =====
create or replace function public.is_owner(b uuid) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.business_members m where m.business_id = b and m.user_id = auth.uid() and m.role = 'owner');
$$;

create or replace function public.my_branch(b uuid) returns uuid
language sql stable security definer set search_path = '' as $$
  select m.branch_id from public.business_members m where m.business_id = b and m.user_id = auth.uid() and m.role = 'branch';
$$;

-- Biznes yaratish: egasi a'zo sifatida avtomatik qo'shiladi (bitta tranzaksiyada)
create or replace function public.create_business(p_name text) returns uuid
language plpgsql security definer set search_path = '' as $$
declare b uuid;
begin
  if auth.uid() is null then raise exception 'not authenticated'; end if;
  if exists (select 1 from public.business_members where user_id = auth.uid() and role = 'owner') then
    raise exception 'already owns a business';
  end if;
  insert into public.businesses (name, owner_id) values (trim(p_name), auth.uid()) returning id into b;
  insert into public.business_members (business_id, user_id, role) values (b, auth.uid(), 'owner');
  return b;
end; $$;

-- Filial va ulash kodi yaratish (faqat egasi)
create or replace function public.create_branch_invite(p_business uuid, p_branch_name text) returns text
language plpgsql security definer set search_path = '' as $$
declare br uuid; c text;
begin
  if not public.is_owner(p_business) then raise exception 'not owner'; end if;
  insert into public.branches (business_id, name) values (p_business, trim(p_branch_name))
    on conflict (business_id, name) do update set name = excluded.name returning id into br;
  c := upper(substr(translate(encode(extensions.gen_random_bytes(12), 'base64'), '+/=0O1I', ''), 1, 8));
  while length(c) < 8 loop c := c || 'X'; end loop;
  insert into public.branch_invites (code, branch_id, created_by) values (c, br, auth.uid());
  return c;
end; $$;

-- Filial telefoni kod bilan qo'shiladi
create or replace function public.join_branch(p_code text) returns uuid
language plpgsql security definer set search_path = '' as $$
declare inv public.branch_invites; b uuid;
begin
  if auth.uid() is null then raise exception 'not authenticated'; end if;
  select * into inv from public.branch_invites where code = upper(trim(p_code)) for update;
  if inv.code is null or inv.used_at is not null or inv.expires_at < now() then raise exception 'invalid or expired code'; end if;
  select business_id into b from public.branches where id = inv.branch_id;
  if exists (select 1 from public.business_members where business_id = b and user_id = auth.uid()) then
    raise exception 'already a member';
  end if;
  insert into public.business_members (business_id, user_id, role, branch_id) values (b, auth.uid(), 'branch', inv.branch_id);
  update public.branch_invites set used_by = auth.uid(), used_at = now() where code = inv.code;
  return inv.branch_id;
end; $$;

revoke execute on function public.is_owner(uuid), public.my_branch(uuid) from public, anon;
revoke execute on function public.create_business(text), public.create_branch_invite(uuid, text), public.join_branch(text) from public, anon;
grant execute on function public.is_owner(uuid), public.my_branch(uuid), public.create_business(text),
  public.create_branch_invite(uuid, text), public.join_branch(text) to authenticated;

-- ===== RLS =====
alter table public.businesses enable row level security;
alter table public.branches enable row level security;
alter table public.business_members enable row level security;
alter table public.branch_invites enable row level security;
alter table public.branch_reports enable row level security;

create policy "a'zo biznesini ko'radi" on public.businesses for select to authenticated
  using (public.is_owner(id) or public.my_branch(id) is not null);
create policy "egasi nomini o'zgartiradi" on public.businesses for update to authenticated
  using (owner_id = (select auth.uid())) with check (owner_id = (select auth.uid()));

create policy "egasi barcha filialni, filial o'zini ko'radi" on public.branches for select to authenticated
  using (public.is_owner(business_id) or public.my_branch(business_id) = id);
create policy "egasi filialni o'chiradi" on public.branches for delete to authenticated
  using (public.is_owner(business_id));

create policy "o'z a'zoligi va egasi hammasini ko'radi" on public.business_members for select to authenticated
  using (user_id = (select auth.uid()) or public.is_owner(business_id));
create policy "egasi filial a'zosini chiqaradi" on public.business_members for delete to authenticated
  using (public.is_owner(business_id) and role = 'branch');

create policy "egasi o'z kodlarini ko'radi" on public.branch_invites for select to authenticated
  using (created_by = (select auth.uid()));

create policy "egasi hammasini, filial o'zini o'qiydi" on public.branch_reports for select to authenticated
  using (public.is_owner(business_id) or public.my_branch(business_id) = branch_id);
create policy "filial o'z hisobotini yozadi" on public.branch_reports for insert to authenticated
  with check (public.my_branch(business_id) = branch_id or (public.is_owner(business_id) and exists (
    select 1 from public.branches br where br.id = branch_id and br.business_id = branch_reports.business_id)));
create policy "filial o'z hisobotini yangilaydi" on public.branch_reports for update to authenticated
  using (public.my_branch(business_id) = branch_id or public.is_owner(business_id))
  with check (public.my_branch(business_id) = branch_id or (public.is_owner(business_id) and exists (
    select 1 from public.branches br where br.id = branch_id and br.business_id = branch_reports.business_id)));

-- ===== Shifrlangan zaxira fayllari (Storage) =====
-- Yo'l: backups/<user_id>/<fayl>. Har kim faqat o'z papkasini ko'radi. Fayl hajmi 50 MB gacha.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('backups', 'backups', false, 52428800, array['application/octet-stream'])
on conflict (id) do nothing;

create policy "o'z zaxirasini o'qiydi" on storage.objects for select to authenticated
  using (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "o'z zaxirasini yuklaydi" on storage.objects for insert to authenticated
  with check (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "o'z zaxirasini yangilaydi" on storage.objects for update to authenticated
  using (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "o'z zaxirasini o'chiradi" on storage.objects for delete to authenticated
  using (bucket_id = 'backups' and (storage.foldername(name))[1] = (select auth.uid())::text);
