package cn.tonglu.app.ui.home

import cn.tonglu.app.data.PostDto
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeCommunityHighlightsTest {
    private val posts = listOf("first", "second", "third", "fourth").map { PostDto(it, "WALL", body = it) }

    @Test fun highlightsKeepTheFirstThreePostsInFeedOrder() {
        assertEquals(listOf("first", "second", "third"), homeCommunityHighlights(posts).map(PostDto::id))
    }

    @Test fun highlightsReturnEveryAvailablePostWhenTheFeedIsShort() {
        val shortFeed = posts.take(2)
        assertEquals(shortFeed, homeCommunityHighlights(shortFeed))
        assertEquals(emptyList<PostDto>(), homeCommunityHighlights(emptyList()))
    }
}
