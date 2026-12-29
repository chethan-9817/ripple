package com.example.ripple.preview

import com.example.ripple.R
import com.example.ripple.ui.model.Bubble
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.model.Status

/** The people and messages in the Figma design. */
internal object Sample {
    const val MY_NAME = "Alex Rivera"
    const val MY_HANDLE = "@alex.ripple"
    val myAvatar = R.drawable.avatar_alex

    val people = listOf(
        Person("pajji", "Pajji", R.drawable.avatar_pajji, "12m away", "Meet at the east entrance?", "09:41", Status.Delivered),
        Person("son", "Son", R.drawable.avatar_son, "34m away", "I’m by the coffee cart.", "09:32", Status.Delivered),
        Person("drdoom", "DR DOOM", R.drawable.avatar_drdoom, "48m away", "Signal loud and clear.", "09:26", Status.Sent),
        Person("mina", "Mina Park", R.drawable.avatar_mina, "63m away", "I saved you a seat.", "09:15", Status.Waiting),
        Person("theo", "Theo Brooks", R.drawable.avatar_theo, "82m away", "See you in a bit.", "08:57", Status.Sent),
        Person("leila", "Leila Chen", R.drawable.avatar_leila, "96m away", "Sent the meetup pin.", "08:44", Status.Delivered),
        Person("nia", "Nia Patel", R.drawable.avatar_nia, "110m away", "That works for me.", "08:31", Status.Delivered),
    )

    fun person(id: String) = people.first { it.id == id }

    val eastEntrance = Bubble("Meet at the east entrance?", "09:34")
    val byTheStairs = Bubble("Yep, I’m by the stairs.", "09:35", Status.Read)
    val failed = Bubble("Head toward the coffee cart.", "09:41", Status.Failed)
    val chat = listOf(
        eastEntrance,
        byTheStairs,
        Bubble("I’ve got the blue tote.", "09:36", Status.Delivered),
        Bubble("I’ll stay here.", "09:37", Status.Sent),
        Bubble("Can you see the sign?", "09:38", Status.Waiting),
        Bubble("I just waved.", "09:39", Status.Unconfirmed),
        Bubble("The crowd is pretty thick.", "09:40", Status.NotSent),
        failed,
    )

    /** The QR code in the design, 21 by 21 squares. It is only a picture. */
    val qr = listOf(
        "#######.#..##.#######",
        "#.....#.#.###.#.....#",
        "#.###.#....##.#.###.#",
        "#.###.#.......#.###.#",
        "#.###.#.#.#...#.###.#",
        "#.....#.##....#.....#",
        "#######..####.#######",
        ".........#.##........",
        "...##...###...##...##",
        "..#.#..#.#...#.#..#.#",
        ".....#....#.....#....",
        "##.....##..##.....##.",
        "###.##.##.####.##.##.",
        "...........##..##....",
        "#######......#....#..",
        "#.....#.#.#...#.#..#.",
        "#.###.#.##...###...##",
        "#.###.#..####.#...#.#",
        "#.###.#..#.####.#...#",
        "#.....#.###...##...##",
        "#######..#...#.#..#.#",
    )
}
