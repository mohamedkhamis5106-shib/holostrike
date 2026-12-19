-- HoloStrike AR — Supabase PostgreSQL Schema & Row Level Security
-- Run this entire script inside your Supabase Dashboard -> SQL Editor.

create extension if not exists pgcrypto;

-- 1. Operator Profiles (linked 1:1 with auth.users)
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text,
  display_name text not null,
  callsign text not null,
  operator_code text not null unique,
  emblem_color_hex text not null default '#22D3EE',
  preferred_weapon text not null default 'PULSE_PISTOL',
  points integer not null default 250,
  owned_weapons jsonb not null default '["PULSE_PISTOL"]'::jsonb,
  weapon_levels jsonb not null default '{"PULSE_PISTOL":1}'::jsonb,
  matches_played integer not null default 0,
  wins integer not null default 0,
  eliminations integer not null default 0,
  targets_hit integer not null default 0,
  revives integer not null default 0,
  shots_fired integer not null default 0,
  shots_hit integer not null default 0,
  stranger_shots_blocked integer not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- Add progression columns safely if upgrading an existing database
alter table public.profiles add column if not exists points integer not null default 250;
alter table public.profiles add column if not exists owned_weapons jsonb not null default '["PULSE_PISTOL"]'::jsonb;
alter table public.profiles add column if not exists weapon_levels jsonb not null default '{"PULSE_PISTOL":1}'::jsonb;

-- 2. Friend Whitelist Requests
create table if not exists public.friend_requests (
  id uuid primary key default gen_random_uuid(),
  from_uid uuid not null references public.profiles(id) on delete cascade,
  from_callsign text not null,
  to_uid uuid not null references public.profiles(id) on delete cascade,
  status text not null default 'PENDING' check (status in ('PENDING', 'ACCEPTED', 'DECLINED')),
  created_at timestamptz not null default now(),
  unique(from_uid, to_uid)
);

-- 3. Mutual Friendships (Whitelist)
create table if not exists public.friendships (
  user_id uuid not null references public.profiles(id) on delete cascade,
  friend_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, friend_id)
);

-- 4. Saved Living-Room Arena Presets
create table if not exists public.arenas (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null references public.profiles(id) on delete cascade,
  name text not null,
  targets_json jsonb not null default '[]'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 5. Private Match Rooms (Whitelist-Gated)
create table if not exists public.rooms (
  id uuid primary key default gen_random_uuid(),
  code text not null unique,
  host_uid uuid not null references public.profiles(id) on delete cascade,
  mode text not null default 'FFA' check (mode in ('FFA', 'TEAM_BATTLE', 'COOP_WAVE')),
  status text not null default 'LOBBY' check (status in ('LOBBY', 'SCANNING', 'SETUP', 'ACTIVE', 'FINISHED')),
  allowed_uids uuid[] not null default '{}',
  member_uids uuid[] not null default '{}',
  score_limit integer not null default 15,
  duration_seconds integer not null default 180,
  loot_interval_seconds integer not null default 25,
  current_wave integer not null default 1,
  red_score integer not null default 0,
  blue_score integer not null default 0,
  created_at timestamptz not null default now(),
  started_at timestamptz,
  ends_at timestamptz
);

-- 6. Room Players (Team, Enrollment Visual Signature, Live Combat State)
create table if not exists public.room_players (
  room_id uuid not null references public.rooms(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  callsign text not null,
  emblem_color_hex text not null default '#22D3EE',
  team text not null default 'NONE' check (team in ('NONE', 'RED', 'BLUE')),
  is_ready boolean not null default false,
  is_scanned boolean not null default false,
  visual_signature jsonb,
  hp integer not null default 100,
  max_hp integer not null default 100,
  shield integer not null default 0,
  state text not null default 'ALIVE' check (state in ('ALIVE', 'DOWNED', 'ELIMINATED')),
  aid_kits integer not null default 1,
  equipped_weapon text not null default 'PULSE_PISTOL',
  active_power_up text,
  power_up_expires_at timestamptz,
  kills integer not null default 0,
  deaths integer not null default 0,
  target_hits integer not null default 0,
  revives integer not null default 0,
  score integer not null default 0,
  last_seen_at timestamptz not null default now(),
  primary key (room_id, user_id)
);

-- 7. Furniture-Anchored Virtual Targets
create table if not exists public.room_targets (
  id uuid primary key default gen_random_uuid(),
  room_id uuid not null references public.rooms(id) on delete cascade,
  type text not null check (type in ('DRONE', 'SHIELD', 'EXPLOSIVE', 'RELAY')),
  furniture_tag text not null,
  yaw_deg double precision not null,
  pitch_deg double precision not null,
  distance_meters double precision not null default 2.5,
  hp integer not null default 60,
  max_hp integer not null default 60,
  is_active boolean not null default true,
  points integer not null default 100,
  placed_by_uid uuid not null references public.profiles(id),
  wave_number integer not null default 1,
  created_at timestamptz not null default now()
);

-- 8. Dynamic Loot Drops (Weapons, Power-Ups, Health Aid-Kits)
create table if not exists public.loot_drops (
  id uuid primary key default gen_random_uuid(),
  room_id uuid not null references public.rooms(id) on delete cascade,
  category text not null check (category in ('WEAPON', 'POWER_UP', 'AID_KIT')),
  item_id text not null,
  furniture_tag text not null,
  yaw_deg double precision not null,
  pitch_deg double precision not null,
  distance_meters double precision not null default 2.2,
  is_claimed boolean not null default false,
  claimed_by_uid uuid references public.profiles(id),
  spawned_at timestamptz not null default now(),
  expires_at timestamptz not null default (now() + interval '45 seconds')
);

-- 9. Match Telemetry Events
create table if not exists public.match_events (
  id uuid primary key default gen_random_uuid(),
  room_id uuid not null references public.rooms(id) on delete cascade,
  type text not null,
  actor_uid uuid not null references public.profiles(id),
  target_uid uuid,
  weapon_id text,
  damage integer not null default 0,
  message text,
  created_at timestamptz not null default now()
);

-- Indexes
create index if not exists idx_profiles_operator_code on public.profiles(operator_code);
create index if not exists idx_rooms_code on public.rooms(code);
create index if not exists idx_room_targets_room on public.room_targets(room_id);
create index if not exists idx_loot_drops_room on public.loot_drops(room_id);
create index if not exists idx_match_events_room_time on public.match_events(room_id, created_at desc);

-- =========================================================================
-- Enable Row Level Security
-- =========================================================================
alter table public.profiles enable row level security;
alter table public.friend_requests enable row level security;
alter table public.friendships enable row level security;
alter table public.arenas enable row level security;
alter table public.rooms enable row level security;
alter table public.room_players enable row level security;
alter table public.room_targets enable row level security;
alter table public.loot_drops enable row level security;
alter table public.match_events enable row level security;

drop policy if exists "profiles_select_authenticated" on public.profiles;
create policy "profiles_select_authenticated" on public.profiles
  for select to authenticated using (true);
drop policy if exists "profiles_insert_own" on public.profiles;
create policy "profiles_insert_own" on public.profiles
  for insert to authenticated with check (auth.uid() = id);
drop policy if exists "profiles_update_own" on public.profiles;
create policy "profiles_update_own" on public.profiles
  for update to authenticated using (auth.uid() = id) with check (auth.uid() = id);

drop policy if exists "friend_req_select" on public.friend_requests;
create policy "friend_req_select" on public.friend_requests
  for select to authenticated using (auth.uid() = from_uid or auth.uid() = to_uid);
drop policy if exists "friend_req_insert" on public.friend_requests;
create policy "friend_req_insert" on public.friend_requests
  for insert to authenticated with check (auth.uid() = from_uid);
drop policy if exists "friend_req_update" on public.friend_requests;
create policy "friend_req_update" on public.friend_requests
  for update to authenticated using (auth.uid() = to_uid or auth.uid() = from_uid);
drop policy if exists "friend_req_delete" on public.friend_requests;
create policy "friend_req_delete" on public.friend_requests
  for delete to authenticated using (auth.uid() = from_uid or auth.uid() = to_uid);

drop policy if exists "friendships_select" on public.friendships;
create policy "friendships_select" on public.friendships
  for select to authenticated using (auth.uid() = user_id or auth.uid() = friend_id);
drop policy if exists "friendships_insert" on public.friendships;
create policy "friendships_insert" on public.friendships
  for insert to authenticated with check (auth.uid() = user_id or auth.uid() = friend_id);
drop policy if exists "friendships_delete" on public.friendships;
create policy "friendships_delete" on public.friendships
  for delete to authenticated using (auth.uid() = user_id or auth.uid() = friend_id);

drop policy if exists "arenas_all_own" on public.arenas;
create policy "arenas_all_own" on public.arenas
  for all to authenticated using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

drop policy if exists "rooms_select_whitelisted" on public.rooms;
create policy "rooms_select_whitelisted" on public.rooms
  for select to authenticated using (auth.uid() = host_uid or auth.uid() = any(allowed_uids));
drop policy if exists "rooms_insert_host" on public.rooms;
create policy "rooms_insert_host" on public.rooms
  for insert to authenticated with check (auth.uid() = host_uid and auth.uid() = any(allowed_uids));
drop policy if exists "rooms_update_whitelisted" on public.rooms;
create policy "rooms_update_whitelisted" on public.rooms
  for update to authenticated
  using (auth.uid() = host_uid or auth.uid() = any(allowed_uids))
  with check (auth.uid() = host_uid or auth.uid() = any(allowed_uids));
drop policy if exists "rooms_delete_host" on public.rooms;
create policy "rooms_delete_host" on public.rooms
  for delete to authenticated using (auth.uid() = host_uid);

create or replace function public.is_room_whitelisted(p_room_id uuid)
returns boolean language sql security definer stable as $$
  select exists (
    select 1 from public.rooms r
    where r.id = p_room_id
      and (auth.uid() = r.host_uid or auth.uid() = any(r.allowed_uids))
  );
$$;

drop policy if exists "room_players_select" on public.room_players;
create policy "room_players_select" on public.room_players
  for select to authenticated using (public.is_room_whitelisted(room_id));
drop policy if exists "room_players_insert" on public.room_players;
create policy "room_players_insert" on public.room_players
  for insert to authenticated with check (public.is_room_whitelisted(room_id) and auth.uid() = user_id);
drop policy if exists "room_players_update" on public.room_players;
create policy "room_players_update" on public.room_players
  for update to authenticated using (public.is_room_whitelisted(room_id));
drop policy if exists "room_players_delete" on public.room_players;
create policy "room_players_delete" on public.room_players
  for delete to authenticated using (public.is_room_whitelisted(room_id));

drop policy if exists "room_targets_all" on public.room_targets;
create policy "room_targets_all" on public.room_targets
  for all to authenticated
  using (public.is_room_whitelisted(room_id))
  with check (public.is_room_whitelisted(room_id));

drop policy if exists "loot_drops_all" on public.loot_drops;
create policy "loot_drops_all" on public.loot_drops
  for all to authenticated
  using (public.is_room_whitelisted(room_id))
  with check (public.is_room_whitelisted(room_id));

drop policy if exists "match_events_select" on public.match_events;
create policy "match_events_select" on public.match_events
  for select to authenticated using (public.is_room_whitelisted(room_id));
drop policy if exists "match_events_insert" on public.match_events;
create policy "match_events_insert" on public.match_events
  for insert to authenticated with check (public.is_room_whitelisted(room_id) and auth.uid() = actor_uid);

create or replace function public.accept_friend_request(p_request_id uuid)
returns void language plpgsql security definer as $$
declare
  v_req public.friend_requests%rowtype;
begin
  select * into v_req from public.friend_requests where id = p_request_id for update;
  if not found or v_req.to_uid <> auth.uid() then
    raise exception 'Friend request not found or unauthorized';
  end if;
  update public.friend_requests set status = 'ACCEPTED' where id = p_request_id;
  insert into public.friendships(user_id, friend_id) values (v_req.from_uid, v_req.to_uid) on conflict do nothing;
  insert into public.friendships(user_id, friend_id) values (v_req.to_uid, v_req.from_uid) on conflict do nothing;
end;
$$;

create or replace function public.join_room_by_code(p_code text)
returns public.rooms language plpgsql security definer as $$
declare
  v_room public.rooms%rowtype;
begin
  select * into v_room from public.rooms where upper(code) = upper(p_code) for update;
  if not found then
    raise exception 'Room code not found';
  end if;
  if not (auth.uid() = v_room.host_uid or auth.uid() = any(v_room.allowed_uids)) then
    raise exception 'Access denied: account is not on the host friend whitelist';
  end if;
  if not (auth.uid() = any(v_room.member_uids)) then
    update public.rooms
      set member_uids = array_append(member_uids, auth.uid())
      where id = v_room.id
      returning * into v_room;
  end if;
  return v_room;
end;
$$;

-- Force PostgREST to reload schema cache immediately
notify pgrst, 'reload schema';
