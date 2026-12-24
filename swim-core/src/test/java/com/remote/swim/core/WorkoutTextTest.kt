package com.remote.swim.core

import org.junit.Assert.*
import org.junit.Test

class WorkoutTextTest {
    /** As the coach wrote it, typing mistakes included. */
    private val coach = """
        Séance du jeudi :

        400 m en crawl rappel technique.

        4^50 m en battements de jambes sur le dos récup :10 s.

        8^50 m en dos normal avec planche .

        20 ^50 m en dos normale (objectif sortir plus haut le bras et plus loin à l’arrière le petit doigt rentre en premier.on ramène l’eau jusqu’à la cuisse.

        4*200 m en crawl normal recup :20 secondes.
    """

    @Test fun readsTheCoachsText() {
        val (workout, guessed) = WorkoutText.parse(coach)!!
        assertEquals("Séance du jeudi", workout.name)
        assertEquals(listOf(
            SwimSet("crawl rappel technique", 1, 400, 30),
            SwimSet("jambes sur le dos", 4, 50, 10),
            SwimSet("dos normal avec planche", 8, 50, 15),
            SwimSet("dos normale", 20, 50, 15),
            SwimSet("crawl normal", 4, 200, 20),
        ), workout.sets)
        assertTrue(workout.focus, workout.focus.startsWith("sortir plus haut le bras"))
        assertTrue(workout.focus, workout.focus.endsWith("jusqu'à la cuisse"))
        assertTrue(guessed)
        assertEquals(2800, workout.totalDistance(25))
    }

    @Test fun halfAnHourKeepsEverySetInOrder() {
        val whole = WorkoutText.parse(coach)!!.workout
        val half = whole.fitTo(30 * 60, planPace(0))
        assertEquals(whole.sets.map { it.label }, half.sets.map { it.label })
        assertEquals(listOf(1 to 200, 2 to 50, 3 to 50, 6 to 50, 2 to 200), half.sets.map { it.reps to it.distance })
        assertTrue("${half.estimateSec(135)}", half.estimateSec(135) in 27 * 60..30 * 60)
        assertSame("short enough already", half, half.fitTo(30 * 60, 135))
    }

    @Test fun readsArabicAsClaudeWritesIt() {
        val (workout, guessed) = WorkoutText.parse("""
            **الحصة 1** — [تحمل] — المجموع: 1200 م — المدة: ~30 دق

            - الإحماء: 200م حرة سهلة، راحة 30ث
            - التقنية: ٤×٥٠م Catch-up r:20ث
            - الرئيسية: 6 × 100 م تحمل، الراحة: 1:15
            - التهدئة: 200 م
            نقطة التركيز اليوم: الزفير تحت الما
        """)!!
        assertEquals("الحصة 1 — [تحمل]", workout.name)
        assertEquals("الزفير تحت الما", workout.focus)
        assertEquals(listOf(
            SwimSet("حرة سهلة", 1, 200, 30),
            SwimSet("Catch-up", 4, 50, 20),
            SwimSet("تحمل", 6, 100, 75, Zone.ENDURANCE),
            SwimSet("التهدئة", 1, 200, 30),
        ), workout.sets)
        assertFalse("the rest after the last swim does not matter", guessed)
    }

    @Test fun readsSeveralSetsInALineAndARestBelow() {
        val sets = WorkoutText.parse("""
            Échauffement : 300 m crawl + 4x50 m jambes, 15 s de récup
            8 x 25 m sprint
            repos 1 min 30
            3x100 (25 m vite, 75 m souple) r 20
        """)!!.workout.sets
        assertEquals(listOf(
            SwimSet("crawl", 1, 300, 30),
            SwimSet("jambes", 4, 50, 15),
            SwimSet("sprint", 8, 25, 90, Zone.SPRINT),
            SwimSet("سباحة", 3, 100, 20),
        ), sets)
    }

    @Test fun textWithoutSetsIsNoWorkout() {
        assertNull(WorkoutText.parse(""))
        assertNull(WorkoutText.parse("Rendez-vous jeudi à 18:30, 30 min avant le cours"))
    }
}
