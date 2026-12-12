package dev.rivervalley.landlord.core;

/** A complete, currently feasible operation. Plans are revalidated against live slots at handover. */
record Job(String key, int power, Role role, long work, Runnable finish) {
    static Job minutes(String key, int power, Role role, int minutes, Runnable finish) {
        return new Job(key,power,role,(long)minutes * Time.MINUTE_WORK,finish);
    }

    long duration(Resident worker) {
        if (worker == null || role == null) return work;
        return work * worker.percent(role) / 100;
    }
}
