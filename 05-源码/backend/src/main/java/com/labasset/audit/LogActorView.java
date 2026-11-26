package com.labasset.audit;

/** 操作人快照（BusinessLog.actor，PersonSnapshot 的最小投影）。 */
public record LogActorView(String id, String name) {

    public static LogActorView of(BizLogRow row) {
        return new LogActorView(String.valueOf(row.actorId()),
                row.actorName() == null ? "#" + row.actorId() : row.actorName());
    }
}
