package cn.tonglu.app.data

import org.junit.Assert.*
import org.junit.Test

class CourseDeletionTest {
    private val course = CourseDto(
        id = "course", name = "高等数学", teacher = "任课老师", location = "A101",
        weekday = 1, startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 5, source = "jwapp",
    )

    @Test fun removingTheMiddleWeekKeepsBothSidesOfAContinuousRange() {
        val deletion = course.deletion(CourseDeleteScope.SelectedWeek, 3)

        assertEquals(course.copy(weeks = listOf(1, 2, 4, 5)), deletion.remaining)
    }

    @Test fun removingTheSelectedWeekAndLaterKeepsTheEarlierDiscreteWeeks() {
        val oddWeeks = course.copy(weeks = listOf(1, 3, 5))
        val deletion = oddWeeks.deletion(CourseDeleteScope.SelectedWeekAndLater, 5)

        assertEquals(oddWeeks.copy(endWeek = 3, weeks = listOf(1, 3)), deletion.remaining)
    }

    @Test fun removingTheOnlyWeekDropsTheCourseRecord() {
        val onlyWeek = course.copy(startWeek = 3, endWeek = 3)

        assertEquals(emptyList<CourseDto>(), onlyWeek.deletion(CourseDeleteScope.SelectedWeek, 3).applyTo(listOf(onlyWeek)))
    }

    @Test fun allWeeksCanBeDeletedWithoutSelectingAWeek() {
        val other = course.copy(id = "other")

        assertEquals(listOf(other), course.deletion(CourseDeleteScope.AllWeeks, null).applyTo(listOf(course, other)))
    }

    @Test fun undoOfWholeCourseRestoresTheOriginalWhileKeepingOtherEdits() {
        val deletion = course.deletion(CourseDeleteScope.AllWeeks, null)
        val editedOther = course.copy(id = "other", location = "B202")

        assertEquals(listOf(editedOther, course), deletion.undoIn(listOf(editedOther)))
    }

    @Test fun undoOfPartialDeletionRestoresTheOriginalWeekRepresentation() {
        val deletion = course.deletion(CourseDeleteScope.SelectedWeek, 3)
        val afterDelete = checkNotNull(deletion.applyTo(listOf(course)))

        assertEquals(listOf(course), deletion.undoIn(afterDelete))
    }

    @Test fun undoDoesNotOverwriteAnEditToTheSameCourse() {
        val deletion = course.deletion(CourseDeleteScope.SelectedWeek, 3)
        val edited = checkNotNull(deletion.remaining).copy(location = "B202")

        assertNull(deletion.undoIn(listOf(edited)))
    }

    @Test fun confirmationDoesNotDeleteAnUpdatedCourse() {
        val deletion = course.deletion(CourseDeleteScope.AllWeeks, null)

        assertNull(deletion.applyTo(listOf(course.copy(location = "B202"))))
    }
}
