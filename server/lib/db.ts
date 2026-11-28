import postgres from "postgres";

type Sql = ReturnType<typeof postgres>;
const g = globalThis as unknown as { __finSql?: Sql };

// postgres() no se conecta hasta la primera consulta, por eso es seguro importarlo en build.
// prepare:false => compatible con poolers en modo transacción (Neon pooler).
export const sql: Sql =
  g.__finSql ??
  (g.__finSql = postgres(process.env.DATABASE_URL ?? "postgres://missing:missing@localhost:5432/missing", {
    max: 5,
    idle_timeout: 20,
    connect_timeout: 10,
    prepare: false,
    onnotice: () => {},
  }));
