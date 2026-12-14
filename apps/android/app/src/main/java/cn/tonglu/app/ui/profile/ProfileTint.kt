package cn.tonglu.app.ui.profile

import androidx.compose.ui.graphics.Color

private val ProfileGreen = Color(0xFF2F9E8F)
private val ProfileOrange = Color(0xFFD46F1F)
private val ProfileBlue = Color(0xFF3578C8)
internal val ProfilePurple = Color(0xFF7956B5)
private val ProfileGray = Color(0xFF667085)

internal enum class ProfileTint(val color: Color) {
    Posts(ProfileBlue), Favorites(ProfileBlue), Likes(ProfileOrange), Scores(ProfileBlue),
    Campus(ProfileGreen), Review(ProfilePurple), History(ProfileGray), Books(ProfileOrange),
    Account(ProfileBlue), School(ProfileBlue), Trust(ProfileGreen), Timetable(ProfileGreen),
    Notifications(ProfileGreen), Appearance(ProfilePurple), Storage(ProfileGray), Lab(ProfilePurple),
    Update(ProfileGray), Feedback(ProfileOrange),
    Name(ProfileBlue), Bio(ProfileGreen), Tags(ProfileOrange), Privacy(ProfilePurple),
}
