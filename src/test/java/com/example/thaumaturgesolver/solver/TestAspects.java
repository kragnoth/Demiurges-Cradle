package com.example.thaumaturgesolver.solver;

/** Aspect table copied from the standalone solver (37 aspects), used only by {@link SolverCheck}. */
final class TestAspects {
    private TestAspects() {}

    /** Each row: tag, then either nothing (primal) or its two components. */
    static final String[][] TABLE = {
        {"aer"},
        {"terra"},
        {"ignis"},
        {"aqua"},
        {"ordo"},
        {"perditio"},
        {"vacuos", "aer", "perditio"},
        {"lux", "aer", "ignis"},
        {"motus", "aer", "ordo"},
        {"gelum", "ignis", "perditio"},
        {"vitreus", "terra", "aer"},
        {"metallum", "terra", "ordo"},
        {"victus", "terra", "aqua"},
        {"permutatio", "perditio", "ordo"},
        {"potentia", "ordo", "ignis"},
        {"volatus", "aer", "motus"},
        {"vinculum", "motus", "perditio"},
        {"tenebrae", "vacuos", "lux"},
        {"mortuus", "victus", "perditio"},
        {"herba", "victus", "terra"},
        {"praecantatio", "potentia", "aer"},
        {"instrumentum", "metallum", "potentia"},
        {"alienis", "vacuos", "tenebrae"},
        {"spiritus", "victus", "mortuus"},
        {"auram", "praecantatio", "aer"},
        {"alkimia", "praecantatio", "aqua"},
        {"vitium", "perditio", "praecantatio"},
        {"fabrico", "permutatio", "instrumentum"},
        {"machina", "motus", "instrumentum"},
        {"exanimis", "motus", "mortuus"},
        {"bestia", "motus", "victus"},
        {"cognitio", "ignis", "spiritus"},
        {"sensus", "aer", "spiritus"},
        {"aversio", "spiritus", "perditio"},
        {"praemunio", "spiritus", "terra"},
        {"desiderium", "spiritus", "vacuos"},
        {"humanus", "spiritus", "victus"}
    };
}
