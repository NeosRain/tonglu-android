package cn.tonglu.app.data

import java.net.URI

/** [guide] 是打开教务之后要做的事；[url] 只收学校自己的教务或登录页。 */
data class SchoolEntry(val name: String, val url: String, val guide: String = OPEN_AND_READ) {
    /** 学校只提供 http 时，登录信息没有加密，要提醒用户。 */
    val insecure: Boolean get() = url.startsWith("http://")
}

private const val OPEN_AND_READ = "在学校官网登录后点「读取课表」"
private const val OPEN_TIMETABLE = "在学校官网登录，打开个人课表后点「读取课表」"
private const val PORTAL = "登录后从学校门户进入教务系统，再点「读取课表」"
private const val CAMPUS_NETWORK = "需要连校园网或学校 VPN。登录后点「读取课表」"

/** 学校官方教务入口，核对日期 2026-12-24。能打开入口不等于已用真实账号验证过课表。 */
object SchoolDirectory {
    val liaoning = listOf(
        // 超星
        SchoolEntry("鞍山师范学院", "https://assh.jw.chaoxing.com/admin/login"),
        SchoolEntry("鞍山职业技术学院", "https://aszyjsxy.jw.chaoxing.com/admin/login"),
        SchoolEntry("渤海船舶职业学院", "https://bhcy.jw.chaoxing.com/admin/login"),
        SchoolEntry("大连工业大学", "http://jwgl.dlpu.edu.cn/admin/login"),
        SchoolEntry("大连科技学院", "https://dlust.jw.chaoxing.com/admin/login"),
        SchoolEntry("大连职业技术学院", "https://jwgl.dlvtc.edu.cn/admin/login"),
        SchoolEntry("辽宁工程职业学院", "https://lngczyxy.jw.chaoxing.com/admin/login"),
        SchoolEntry("辽宁建筑职业学院", "https://cxjw.lnjzxy.edu.cn/admin/login"),
        SchoolEntry("辽宁科技大学", "https://ustl.jw.chaoxing.com/admin/login"),
        SchoolEntry("盘锦职业技术学院", "https://pjzy.jw.chaoxing.com/admin/login"),
        // 正方
        SchoolEntry("大连大学", "https://webvpn.dlu.edu.cn/login", PORTAL),
        SchoolEntry("大连海洋大学", "https://portal.dlou.edu.cn/auth/cas/login?service=https%3A%2F%2Fjwxt.dlou.edu.cn%2Fsso%2Fddlogin"),
        SchoolEntry("辽宁地质工程职业学院", "https://jw.lngc.edu.cn/xtgl/login_slogin.html"),
        SchoolEntry("辽宁工业大学", "https://jwglxt.lnut.edu.cn/"),
        SchoolEntry("辽宁生态工程职业学院", "https://zf.lnstzy.cn/jwglxt/xtgl/login_slogin.html"),
        SchoolEntry("辽宁现代服务职业技术学院", "https://jwxt.lnxdfwxy.edu.cn/jwglxt/xtgl/login_slogin.html"),
        SchoolEntry("沈阳城市学院", "https://jw.shenyangcu.edu.cn:14304/jwglxt/xtgl/login_slogin.html"),
        SchoolEntry("沈阳化工大学", "https://jws.syuct.edu.cn/default2.aspx", OPEN_TIMETABLE),
        SchoolEntry("沈阳理工大学", "https://jxw.sylu.edu.cn/"),
        SchoolEntry("沈阳师范大学", "http://jwxt.synu.edu.cn/jwglxt/", CAMPUS_NETWORK),
        SchoolEntry("中国医科大学", "http://jw.cmu.edu.cn/jwglxt/xtgl/login_slogin.html", CAMPUS_NETWORK),
        // 强智
        SchoolEntry("渤海大学", "http://bdjw.bhu.edu.cn/jsxsd/", CAMPUS_NETWORK),
        SchoolEntry("锦州医科大学", "http://jwgl.jzmu.edu.cn:9995/jsxsd/", CAMPUS_NETWORK),
        SchoolEntry("辽宁对外经贸学院", "https://jwpt.luibe.edu.cn/jsxsd/", OPEN_TIMETABLE),
        SchoolEntry("辽宁理工学院", "https://jwoa.lise.edu.cn/", OPEN_TIMETABLE),
        SchoolEntry("沈阳大学", "https://sdjw.syu.edu.cn/", OPEN_TIMETABLE),
        SchoolEntry("沈阳工程学院", "https://jwxt.sie.edu.cn/jsxsd/", CAMPUS_NETWORK),
        SchoolEntry("沈阳工业大学", "https://jwxt.sut.edu.cn/jsxsd/", OPEN_TIMETABLE),
        // 树维
        SchoolEntry("大连海事大学", "http://jw.xpaas.dlmu.edu.cn/eams", CAMPUS_NETWORK),
        SchoolEntry("大连理工大学", "http://jxgl.dlut.edu.cn/student/for-std/course-table"),
        SchoolEntry("辽宁科技学院", "https://mea.lnist.edu.cn/eams/loginExt.action"),
        SchoolEntry("辽宁师范大学", "http://jwgl2022.lnnu.edu.cn/eams/homeExt.action", CAMPUS_NETWORK),
        SchoolEntry("沈阳建筑大学", "http://111.117.146.166/eams/loginExt.action"),
        // 金智
        SchoolEntry("大连财经学院", "https://jw.dlufe.edu.cn/"),
        SchoolEntry("大连工程学院", "https://jw.dlutci.edu.cn/"),
        SchoolEntry("东北大学", "https://jwxt.neu.edu.cn/", CAMPUS_NETWORK),
        SchoolEntry("辽宁师范大学海华学院", "http://jwxt.lshhxy.edu.cn/jwapp/sys/emapfunauth/pages/funauth-login.do"),
        SchoolEntry("沈阳科技学院", "http://jwxt.syist.edu.cn:30334/jwapp/sys/emaphome/portal/index.do"),
        // URP
        SchoolEntry("大连民族大学", "http://jwyd.dlnu.edu.cn/sjd/#/login"),
        SchoolEntry("东北财经大学", "http://zhjw.dufe.edu.cn/", CAMPUS_NETWORK),
        SchoolEntry("辽宁大学", "http://jwstudent.lnu.edu.cn/login"),
        SchoolEntry("沈阳农业大学", "https://jwc.syau.edu.cn/info/1033/4703.htm", "从学校教务处页面进入教务系统，打开个人课表后点「读取课表」"),
        // 青果
        SchoolEntry("大连东软信息学院", "https://newjw.neusoft.edu.cn/jwweb/", CAMPUS_NETWORK),
        SchoolEntry("辽宁金融职业学院", "https://jw.lnfvc.edu.cn/lnjrjw/cas/login.action", OPEN_TIMETABLE),
        SchoolEntry("沈阳音乐学院", "https://gl.sycm.edu.cn/Jwweb/", OPEN_TIMETABLE),
        // 其他
        SchoolEntry("大连交通大学", "http://jw.djtu.edu.cn/academic/common/security/affairLogin.jsp"),
        SchoolEntry("沈阳体育学院", "http://jwgl.syty.edu.cn/", OPEN_TIMETABLE),
        // 只有统一登录页
        SchoolEntry("大连外国语大学", "http://cas.dlufl.edu.cn/cas/login", PORTAL),
        SchoolEntry("大连艺术学院", "https://dycas.dac.edu.cn/cas/login", PORTAL),
        SchoolEntry("辽宁工程技术大学", "https://authserver.lntu.edu.cn/authserver/login", PORTAL),
        SchoolEntry("辽宁何氏医学院", "https://cas.he-edu.com/tpass/login", PORTAL),
        SchoolEntry("辽宁石油化工大学", "https://auth.lnpu.edu.cn/sso/login", PORTAL),
        SchoolEntry("辽宁医药职业学院", "https://authserver.lnvcm.edu.cn/authserver/login", PORTAL),
        SchoolEntry("沈阳工学院", "https://tpass.situ.edu.cn/tpass/login", PORTAL),
        SchoolEntry("中国刑事警察学院", "http://cas.cipuc.edu.cn/tpass/login", PORTAL),
    )

    fun find(name: String?): SchoolEntry? = liaoning.firstOrNull { it.name == name }

    /** 目录里的学校只有 http 入口时放行；用户自己填的地址仍要求 HTTPS。 */
    internal fun knownUrl(url: String): Boolean = liaoning.any { it.url == url }

    fun search(query: String): List<SchoolEntry> = liaoning.filter { it.name.contains(query.trim(), ignoreCase = true) }
}

/** 需要放行 http 的学校域名，和 res/xml/network_security_config.xml 保持一致（有测试）。 */
internal fun insecureSchoolHosts(): Set<String> =
    SchoolDirectory.liaoning.filter { it.insecure }.map { URI(it.url).host }.toSet()
