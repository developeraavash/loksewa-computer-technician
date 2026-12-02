-- LokSewa Computer Technician Prep — Supabase Schema (PostgreSQL + RLS)

create table if not exists public.syllabus_units (
  id text primary key,
  badge text not null,
  title text not null,
  exam_question_count integer not null default 2,
  subtopics_summary text not null default '',
  reference_url text not null default '',
  sort_order integer not null default 1,
  created_at timestamptz not null default now()
);

create table if not exists public.mcq_questions (
  id text primary key,
  unit_id text not null references public.syllabus_units(id) on delete cascade,
  subtopic_code text not null default '',
  question text not null,
  options jsonb not null,
  correct_index smallint not null check (correct_index between 0 and 3),
  explanation text not null default '',
  is_active boolean not null default true,
  created_at timestamptz not null default now()
);

create index if not exists idx_mcq_questions_unit_active
  on public.mcq_questions (unit_id, is_active);

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text,
  full_name text,
  avatar_url text,
  auth_provider text not null default 'email',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.exam_attempts (
  id bigint generated always as identity primary key,
  user_id uuid references auth.users(id) on delete set null,
  exam_title text not null,
  net_score numeric(5,2) not null,
  correct_count integer not null,
  wrong_count integer not null,
  skipped_count integer not null,
  passed boolean not null,
  created_at timestamptz not null default now()
);

create index if not exists idx_exam_attempts_user_id
  on public.exam_attempts (user_id);

alter table public.syllabus_units enable row level security;
alter table public.mcq_questions enable row level security;
alter table public.profiles enable row level security;
alter table public.exam_attempts enable row level security;

grant select on public.syllabus_units, public.mcq_questions to anon, authenticated;
grant select, insert, update on public.profiles to authenticated;
grant insert on public.exam_attempts to anon, authenticated;
grant select on public.exam_attempts to authenticated;

create policy "Public read syllabus_units"
  on public.syllabus_units for select to anon, authenticated using (true);

create policy "Public read active mcq_questions"
  on public.mcq_questions for select to anon, authenticated using (is_active = true);

create policy "Users can view own profile"
  on public.profiles for select to authenticated using ((select auth.uid()) = id);

create policy "Users can insert own profile"
  on public.profiles for insert to authenticated with check ((select auth.uid()) = id);

create policy "Users can update own profile"
  on public.profiles for update to authenticated
  using ((select auth.uid()) = id) with check ((select auth.uid()) = id);

create policy "Anonymous bounded insert exam_attempts"
  on public.exam_attempts for insert to anon
  with check (user_id is null and net_score >= 0 and net_score <= 100);

create policy "Authenticated users can view own exam attempts"
  on public.exam_attempts for select to authenticated using ((select auth.uid()) = user_id);

create policy "Authenticated users can insert own exam attempts"
  on public.exam_attempts for insert to authenticated
  with check (user_id is null or (select auth.uid()) = user_id);

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.profiles (id, email, full_name, avatar_url, auth_provider)
  values (
    new.id,
    new.email,
    coalesce(new.raw_user_meta_data ->> 'full_name', new.raw_user_meta_data ->> 'name', split_part(coalesce(new.email, 'aspirant'), '@', 1)),
    new.raw_user_meta_data ->> 'avatar_url',
    coalesce(new.raw_app_meta_data ->> 'provider', 'email')
  )
  on conflict (id) do update set
    email = excluded.email,
    full_name = coalesce(excluded.full_name, public.profiles.full_name),
    avatar_url = coalesce(excluded.avatar_url, public.profiles.avatar_url),
    updated_at = now();
  return new;
end;
$$;

revoke execute on function public.handle_new_user() from public, anon, authenticated;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();
