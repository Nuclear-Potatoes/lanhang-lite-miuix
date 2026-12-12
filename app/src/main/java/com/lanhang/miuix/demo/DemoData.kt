package com.lanhang.miuix.demo

import com.google.gson.JsonObject
import com.lanhang.miuix.grades.GradeItem
import com.lanhang.miuix.grades.GradeSemester
import com.lanhang.miuix.moments.CommentEntry
import com.lanhang.miuix.moments.LikeEntry
import com.lanhang.miuix.moments.MomentFeed
import com.lanhang.miuix.moments.UserInfoCache
import com.lanhang.miuix.net.Department
import com.lanhang.miuix.net.DepartmentBranches
import com.lanhang.miuix.net.OrgEntry
import com.lanhang.miuix.net.StaffBrief
import com.lanhang.miuix.net.StaffInfo
import com.lanhang.miuix.net.StaffSearchHit
import com.lanhang.miuix.schedule.Course
import com.lanhang.miuix.schedule.DaySchedule
import com.lanhang.miuix.schedule.Period
import com.lanhang.miuix.schedule.ScheduleData
import com.lanhang.miuix.schedule.ScheduleResponse
import com.lanhang.miuix.schedule.WeekInfo
import com.lanhang.miuix.session.Session

/**
 * 演示版（productFlavor = demo）的全部测试数据。
 *
 * 所有数据都在内存里生成，**不发起任何网络请求**；调用点统一用 [BuildConfig.DEMO]
 * 判断后再取这里的数据，self / plain 两个版本完全不受影响。
 */
object DemoData {

    /** 测试用户 */
    const val ME: String = "demo-20230001"
    private const val FRIEND_A = "demo-20230002"
    private const val FRIEND_B = "demo-20230003"
    private const val CLASSMATE_A = "demo-20230101"
    private const val CLASSMATE_B = "demo-20230102"
    private const val CLASSMATE_C = "demo-20230103"
    private const val CLASSMATE_D = "demo-20230104"
    private const val CLASSMATE_E = "demo-20230105"
    private const val CLASSMATE_F = "demo-20230106"

    const val USERNAME: String = "20230001"
    const val NAME: String = "林小航"
    const val STAFF_NO: String = "20230001"
    const val DEPARTMENT: String = "航空工程学院"
    const val TOKEN: String = "demo-local-token"
    /** 身份码二维码内容：本地固定测试串 */
    const val QR_CODE: String = "DEMO|20230001|测试用户"

    /** 当前演示学期（与成绩页默认选中项一致） */
    private const val CURRENT_TERM = "2026-2027-1"

    // ------------------------------------------------------------ 用户

    private val people: Map<String, StaffInfo> = linkedMapOf(
        ME to StaffInfo(
            id = ME, name = NAME, code = USERNAME, mobile = "138****8000", company_id = "demo",
            depart_id = "dept-aviation", depart_name = DEPARTMENT,
            staffNo = STAFF_NO, email = "linxiaohang@nchu.edu.cn",
            portraitUrl = "", userType = 0, extra = """{"org":"$DEPARTMENT"}""",
        ),
        FRIEND_A to StaffInfo(
            id = FRIEND_A, name = "陈思远", code = "20230002", mobile = "139****0002",
            company_id = "demo", depart_id = "dept-aviation-2301", depart_name = "飞行器设计2301班",
            staffNo = "20230002@stu.nchu.edu.cn", email = "chensiyuan@nchu.edu.cn",
            portraitUrl = "", userType = 0,
        ),
        FRIEND_B to StaffInfo(
            id = FRIEND_B, name = "苏晚晴", code = "20230003", mobile = "139****0003",
            company_id = "demo", depart_id = "dept-aviation-2301", depart_name = "飞行器设计2301班",
            staffNo = "20230003@stu.nchu.edu.cn", email = "suwanqing@nchu.edu.cn",
            portraitUrl = "", userType = 0,
        ),
        CLASSMATE_A to StaffInfo(
            id = CLASSMATE_A, name = "王浩然", code = "20230101", mobile = "137****0101",
            company_id = "demo", depart_id = "dept-aviation", depart_name = DEPARTMENT,
            staffNo = "20230101@stu.nchu.edu.cn", email = "wanghaoran@nchu.edu.cn",
            portraitUrl = "", userType = 0,
        ),
        CLASSMATE_B to StaffInfo(
            id = CLASSMATE_B, name = "李梦琪", code = "20230102", mobile = "137****0102",
            company_id = "demo", depart_id = "dept-aviation", depart_name = DEPARTMENT,
            staffNo = "20230102@stu.nchu.edu.cn", email = "limengqi@nchu.edu.cn",
            portraitUrl = "", userType = 0,
        ),
        CLASSMATE_C to StaffInfo(
            id = CLASSMATE_C, name = "赵一鸣", code = "20230103", mobile = "137****0103",
            company_id = "demo", depart_id = "dept-aviation", depart_name = DEPARTMENT,
            staffNo = "20230103@stu.nchu.edu.cn", email = "zhaoyiming@nchu.edu.cn",
            portraitUrl = "", userType = 0,
        ),
        CLASSMATE_D to StaffInfo(
            id = CLASSMATE_D, name = "周雨桐", code = "20230104", mobile = "137****0104",
            company_id = "demo", depart_id = "dept-aviation", depart_name = DEPARTMENT,
            staffNo = "20230104@stu.nchu.edu.cn", email = "zhouyutong@nchu.edu.cn",
            portraitUrl = "", userType = 0,
        ),
        CLASSMATE_E to StaffInfo(
            id = CLASSMATE_E, name = "孙嘉诚", code = "20230105", mobile = "137****0105",
            company_id = "demo", depart_id = "dept-aviation-2301", depart_name = "飞行器设计2301班",
            staffNo = "20230105@stu.nchu.edu.cn", email = "sunjiacheng@nchu.edu.cn",
            portraitUrl = "", userType = 0,
        ),
        CLASSMATE_F to StaffInfo(
            id = CLASSMATE_F, name = "何欣怡", code = "20230106", mobile = "137****0106",
            company_id = "demo", depart_id = "dept-aviation-2301", depart_name = "飞行器设计2301班",
            staffNo = "20230106@stu.nchu.edu.cn", email = "hexinyi@nchu.edu.cn",
            portraitUrl = "", userType = 0,
        ),
    )

    fun meStaff(): StaffInfo = people.getValue(ME)

    fun staffById(uid: String): StaffInfo? = people[uid]

    /** 写入假登录态并填充工作圈/通讯录共用的用户缓存 */
    fun seed() {
        Session.username = USERNAME
        Session.userId = ME
        Session.name = NAME
        Session.token = TOKEN
        Session.staffNo = STAFF_NO
        Session.department = DEPARTMENT
        Session.companyId = "demo"
        Session.email = "linxiaohang@nchu.edu.cn"
        // 头像留空 → 界面用姓名首字头像，不加载任何网络图片
        Session.avatarUrl = ""
        people.values.forEach { staff ->
            UserInfoCache.put(
                StaffBrief(
                    id = staff.id,
                    name = staff.name,
                    portrait_url = staff.portraitUrl,
                    depart_name = staff.depart_name,
                    duty_name = "学生",
                    company_id = staff.company_id,
                    staffNo = staff.staffNo,
                )
            )
        }
    }

    // ------------------------------------------------------------ 课表

    private fun course(name: String, teacher: String, room: String): Course =
        Course(name = name, teacher = teacher, room = room, weekRange = "1-20", oddEven = null)

    private fun day(name: String, vararg slots: Pair<Int, List<Course>>): DaySchedule =
        DaySchedule(
            dayName = name,
            periods = slots.map { (period, courses) -> Period(periodName = period.toString(), courses = courses) },
        )

    /** 本周测试课表：周一至周五，每天 2-4 门 */
    val schedule: ScheduleResponse by lazy {
        val math = course("高等数学A", "张建国", "教3-201")
        val physics = course("大学物理", "刘敏", "教2-105")
        val english = course("大学英语", "Emily", "外语楼-402")
        val aerospace = course("航空航天概论", "吴天宇", "教1-301")
        val drawing = course("工程制图", "郑海涛", "工训楼-205")
        val linear = course("线性代数", "张建国", "教3-108")
        val circuit = course("电路分析基础", "陈立", "教2-306")
        val programming = course("程序设计基础", "黄蓉", "机房A-201")
        val politics = course("形势与政策", "马晓东", "学术礼堂")
        val mechanics = course("材料力学", "何思远", "教1-210")
        val lab = course("大学物理实验", "刘敏", "物理实验中心B-102")
        val pe = course("体育（篮球）", "高山", "东区篮球场")

        ScheduleResponse(
            code = 0,
            msg = "demo",
            data = ScheduleData(
                termId = CURRENT_TERM,
                weekInfo = WeekInfo(currentWeek = "8", startWeek = "1", endWeek = "20"),
                schedule = listOf(
                    day(
                        "星期一",
                        1 to listOf(math),
                        2 to listOf(math),
                        3 to listOf(physics),
                        4 to listOf(physics),
                        5 to listOf(aerospace),
                    ),
                    day(
                        "星期二",
                        1 to listOf(english),
                        2 to listOf(english),
                        3 to listOf(drawing),
                        4 to listOf(drawing),
                        7 to listOf(pe),
                    ),
                    day(
                        "星期三",
                        1 to listOf(linear),
                        2 to listOf(linear),
                        3 to listOf(circuit),
                        4 to listOf(circuit),
                        5 to listOf(programming),
                        6 to listOf(programming),
                        9 to listOf(politics),
                    ),
                    day(
                        "星期四",
                        1 to listOf(physics),
                        2 to listOf(physics),
                        5 to listOf(mechanics),
                        6 to listOf(mechanics),
                        7 to listOf(lab),
                        8 to listOf(lab),
                    ),
                    day(
                        "星期五",
                        1 to listOf(math),
                        2 to listOf(math),
                        3 to listOf(english),
                        4 to listOf(english),
                    ),
                ),
            ),
        )
    }

    /** 本学期全部课程名（课程配色表用） */
    fun courseNames(): List<String> =
        schedule.data?.schedule.orEmpty()
            .flatMap { it.periods.orEmpty() }
            .flatMap { it.courses.orEmpty() }
            .mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()
            .sorted()

    // ------------------------------------------------------------ 成绩

    fun semesters(): List<GradeSemester> = listOf(
        GradeSemester(id = CURRENT_TERM, name = "2026-2027学年第1学期", current = "1"),
        GradeSemester(id = "2025-2026-2", name = "2025-2026学年第2学期", current = "0"),
    )

    fun scores(term: String): List<GradeItem> = when (term) {
        CURRENT_TERM -> listOf(
            grade("高等数学A", "5.0", "92", "必修", "考试", "MATH1001", term),
            grade("大学物理", "4.0", "88", "必修", "考试", "PHYS1002", term),
            grade("大学英语", "2.0", "85", "必修", "考试", "ENGL1003", term),
            grade("航空航天概论", "2.0", "90", "选修", "考查", "AERO1004", term),
            grade("工程制图", "3.0", "82", "必修", "考试", "DRAW1005", term),
            grade("程序设计基础", "3.0", "95", "必修", "考试", "CS1006", term),
            grade("体育（篮球）", "1.0", "89", "必修", "考查", "PE1007", term),
            grade("形势与政策", "1.0", "78", "必修", "考查", "POLI1008", term),
        )
        "2025-2026-2" -> listOf(
            grade("线性代数", "3.0", "84", "必修", "考试", "MATH0901", term),
            grade("电路分析基础", "3.5", "79", "必修", "考试", "EE0902", term),
            grade("材料力学", "3.0", "86", "必修", "考试", "MECH0903", term),
            grade("大学物理实验", "1.5", "91", "必修", "考查", "PHYS0904", term),
            grade("思想道德与法治", "3.0", "83", "必修", "考试", "POLI0905", term),
            grade("信息技术基础", "2.0", "88", "必修", "考试", "CS0906", term),
            grade("工程训练", "1.0", "优", "选修", "考查", "PRAC0907", term),
        )
        else -> emptyList()
    }

    private fun grade(
        name: String,
        credit: String,
        score: String,
        nature: String,
        examMode: String,
        code: String,
        term: String,
    ): GradeItem = GradeItem(
        courseName = name,
        credit = credit,
        score = score,
        nature = nature,
        attribute = nature,
        examMode = examMode,
        hours = null,
        courseCode = code,
        termId = term,
    )

    // ------------------------------------------------------------ 工作圈 / 相册

    private fun contentJson(text: String): String = JsonObject().apply {
        addProperty("text", text)
    }.toString()

    private val now: Long = System.currentTimeMillis()

    private fun like(feedId: String, uid: String, minutesAgo: Long): LikeEntry = LikeEntry(
        like_id = "demo-like-$feedId-$uid",
        feed_id = feedId,
        user_id = uid,
        create_dt = now - minutesAgo * 60_000,
    )

    private fun comment(
        feedId: String,
        index: Int,
        uid: String,
        text: String,
        minutesAgo: Long,
    ): CommentEntry = CommentEntry(
        comment_id = "demo-comment-$feedId-$index",
        feed_id = feedId,
        user_id = uid,
        type = 1,
        content = text,
        reply_to = null,
        create_dt = now - minutesAgo * 60_000,
    )

    /** 公共时间线：5 篇测试帖子，其中 2 篇作者是测试用户（相册里能看到） */
    val feeds: List<MomentFeed> by lazy {
        listOf(
            MomentFeed(
                feed_id = "demo-feed-1",
                user_id = ME,
                type = 1,
                content = contentJson("图书馆前的银杏黄了，演示版的第一条动态。"),
                create_dt = now - 15 * 60_000,
                likes = listOf(like("demo-feed-1", FRIEND_A, 10), like("demo-feed-1", FRIEND_B, 8)),
                comments = listOf(comment("demo-feed-1", 1, FRIEND_A, "拍得真好看！", 6)),
            ),
            MomentFeed(
                feed_id = "demo-feed-2",
                user_id = FRIEND_A,
                type = 1,
                content = contentJson("实验室调试到十点，飞控板终于跑通了。"),
                create_dt = now - 40 * 60_000,
                likes = listOf(like("demo-feed-2", ME, 30), like("demo-feed-2", FRIEND_B, 25)),
                comments = listOf(comment("demo-feed-2", 1, FRIEND_B, "大佬带带我", 20)),
            ),
            MomentFeed(
                feed_id = "demo-feed-3",
                user_id = FRIEND_B,
                type = 1,
                content = contentJson("食堂三楼的瓦罐汤回归了，推荐。"),
                create_dt = now - 2 * 60 * 60_000,
                likes = listOf(like("demo-feed-3", ME, 100), like("demo-feed-3", FRIEND_A, 90)),
                comments = emptyList(),
            ),
            MomentFeed(
                feed_id = "demo-feed-4",
                user_id = ME,
                type = 1,
                content = contentJson("周一的早八，靠这杯咖啡续命。"),
                create_dt = now - 5 * 60 * 60_000,
                likes = listOf(like("demo-feed-4", FRIEND_B, 280)),
                comments = listOf(comment("demo-feed-4", 1, FRIEND_B, "同早八，太难了", 260)),
            ),
            MomentFeed(
                feed_id = "demo-feed-5",
                user_id = FRIEND_A,
                type = 1,
                content = contentJson("周末去梅岭徒步，空气很好，下次一起。"),
                create_dt = now - 26 * 60 * 60_000,
                likes = listOf(like("demo-feed-5", ME, 1500)),
                comments = emptyList(),
            ),
        )
    }

    /** [userId] 为空 = 公共时间线；非空 = 某个人的时间线（相册/个人主页） */
    fun feedPage(userId: String?, fromFeedId: String?): List<MomentFeed> {
        val all = if (userId.isNullOrEmpty()) feeds else feeds.filter { it.user_id == userId }
        val start = if (fromFeedId.isNullOrEmpty()) 0 else all.indexOfFirst { it.feed_id == fromFeedId } + 1
        if (start <= 0) return all
        return all.drop(start)
    }

    /** 演示版发表动态：只在本机插入一条，不发请求 */
    fun publishLocal(text: String): MomentFeed = MomentFeed(
        feed_id = "demo-local-${System.currentTimeMillis()}",
        user_id = ME,
        type = 1,
        content = contentJson(text),
        create_dt = System.currentTimeMillis(),
        likes = emptyList(),
        comments = emptyList(),
    )

    // ------------------------------------------------------------ 通讯录

    private fun member(id: String, parentId: String): OrgEntry {
        val staff = people.getValue(id)
        return OrgEntry(
            id = id,
            parentId = parentId,
            type = 0,
            name = staff.name.orEmpty(),
            portraitUrl = "",
            mobile = staff.mobile.orEmpty(),
            dutyName = "学生",
            memberCount = 0,
            order = 0,
        )
    }

    /** 组织树：一个学院 + 一个班级（9 条成员名单） */
    fun contactsTree(): List<Department> = listOf(
        Department(
            id = "dept-aviation",
            parentId = "",
            name = DEPARTMENT,
            fullName = DEPARTMENT,
            memberCount = 9,
            managerId = ME,
        ),
        Department(
            id = "dept-aviation-2301",
            parentId = "dept-aviation",
            name = "飞行器设计2301班",
            fullName = "$DEPARTMENT/飞行器设计2301班",
            memberCount = 4,
            managerId = FRIEND_A,
        ),
    )

    fun contactBranches(deptId: String?, offset: Int, limit: Int): DepartmentBranches {
        val entries = when (deptId) {
            "dept-aviation" -> listOf(
                OrgEntry(
                    id = "dept-aviation-2301",
                    parentId = "dept-aviation",
                    type = 1,
                    name = "飞行器设计2301班",
                    memberCount = 4,
                ),
                member(ME, "dept-aviation"),
                member(CLASSMATE_A, "dept-aviation"),
                member(CLASSMATE_B, "dept-aviation"),
                member(CLASSMATE_C, "dept-aviation"),
                member(CLASSMATE_D, "dept-aviation"),
            )
            "dept-aviation-2301" -> listOf(
                member(CLASSMATE_E, "dept-aviation-2301"),
                member(CLASSMATE_F, "dept-aviation-2301"),
                member(FRIEND_A, "dept-aviation-2301"),
                member(FRIEND_B, "dept-aviation-2301"),
            )
            else -> emptyList()
        }
        val page = entries.drop(offset.coerceAtLeast(0)).take(if (limit > 0) limit else entries.size)
        return DepartmentBranches(
            totalCount = entries.size,
            count = page.size,
            offset = offset,
            limit = limit,
            data = page,
        )
    }

    fun searchContacts(query: String): List<StaffSearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return people.values
            .filter {
                it.name.orEmpty().contains(q, ignoreCase = true) ||
                    it.staffNo.orEmpty().contains(q, ignoreCase = true)
            }
            .map {
                StaffSearchHit(
                    id = it.id.orEmpty(),
                    name = it.name.orEmpty(),
                    portraitUrl = "",
                    staffNo = it.staffNo.orEmpty(),
                    email = it.email.orEmpty(),
                    userType = 0,
                    dutyName = "学生",
                    mobile = it.mobile.orEmpty(),
                )
            }
    }
}
