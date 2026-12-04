# Founding verifiers

A student becomes a verifier only by passing the final demonstration of a completed path (R1). At launch nobody
has done that yet, so the team enables a handful of **founding verifiers** by hand, once (R2).

- A founder is a Verificador senior while their reliability is **90 or more**, even without the Gold rank.
- A founder whose reliability falls under 90 is not senior, like any other verifier.
- `GET /api/v1/verifier-profiles/me` and `GET /api/v1/verifier-reliabilities/{verifierUserId}` show `founder`.

There is no endpoint, command or Flyway migration that marks founders. Run the SQL below once, by hand, against the
production database after V25 is applied.

## One-time SQL

Edit the `founders` list (institutional email and the skill tags of `skill-catalog.json` each founder reviews) and run
it in one transaction. It is safe to run again: it creates what is missing and only marks the listed users.

```sql
BEGIN;

CREATE TEMP TABLE founders (email text PRIMARY KEY, skill_tags jsonb NOT NULL) ON COMMIT DROP;
INSERT INTO founders (email, skill_tags) VALUES
    ('founder.one@upc.edu.pe', '["http-basics", "rest-api-design"]'),
    ('founder.two@upc.edu.pe', '["sql-fundamentals"]');

-- 1. The verifier profile: created when the user has none (skills sorted, as the application keeps them).
INSERT INTO verifier_profiles (verifier_user_id, skill_tags, available, verified, rating, review_count, created_at,
                               suspended, founder)
SELECT u.id,
       (SELECT jsonb_agg(tag ORDER BY tag) FROM jsonb_array_elements_text(f.skill_tags) AS tag),
       true, true, 0, 0, now(), false, true
FROM founders f
JOIN users u ON u.email = f.email
WHERE NOT EXISTS (SELECT 1 FROM verifier_profiles p WHERE p.verifier_user_id = u.id);

-- 2. The flag, also for users who already had a profile (their skills are not changed).
UPDATE verifier_profiles p
SET founder = true
FROM founders f
JOIN users u ON u.email = f.email
WHERE p.verifier_user_id = u.id;

-- 3. The reliability record, which starts at 100 as in the application. Without it nobody is senior.
INSERT INTO verifier_reliabilities (verifier_user_id, resolved_cases_count, overturned_decisions_count,
                                    sanctions_count, score, updated_at, missed_deadlines_count)
SELECT u.id, 0, 0, 0, 100, now(), 0
FROM founders f
JOIN users u ON u.email = f.email
WHERE NOT EXISTS (SELECT 1 FROM verifier_reliabilities r WHERE r.verifier_user_id = u.id);

-- Check: every listed email must appear here with founder = true.
SELECT u.email, p.founder, p.skill_tags, r.score
FROM founders f
JOIN users u ON u.email = f.email
JOIN verifier_profiles p ON p.verifier_user_id = u.id
JOIN verifier_reliabilities r ON r.verifier_user_id = u.id;

COMMIT;
```

An email that is not registered is skipped and does not appear in the check; register the user first and run it
again. New cases of those skills go to the founders right away. Cases that were already waiting are assigned when a
verifier of those skills switches their availability on, so each founder can switch it off and on once
(`PATCH /api/v1/verifier-profiles/me/availability`) to take them.

To undo it for one user: `UPDATE verifier_profiles SET founder = false WHERE verifier_user_id = <id>;`
