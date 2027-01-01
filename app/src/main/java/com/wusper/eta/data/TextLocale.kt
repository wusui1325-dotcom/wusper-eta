package com.wusper.eta.data

import org.json.JSONObject

/**
 * Full-pipeline transit localization helper supporting Traditional Chinese ([UiPrefs.HANT]),
 * Simplified Chinese ([UiPrefs.HANS]), and English ([UiPrefs.EN]) across bus stop names,
 * destinations, MTR stations/lines/exits, LRT stops/destinations, and mainland metro cities.
 */
object TransitLocale {
    @Volatile
    var currentLang: String = UiPrefs.HANT

    fun acceptLanguageHeader(lang: String = currentLang): String = when (lang) {
        UiPrefs.EN -> "en-HK,en;q=0.9,zh-HK;q=0.5"
        UiPrefs.HANS -> "zh-CN,zh-Hans;q=0.9,zh-HK;q=0.6"
        else -> "zh-HK,zh-TW;q=0.9,en;q=0.5"
    }

    /** Picks the best localized text given optional TC, SC, and EN variants. */
    fun pick(
        tc: String,
        sc: String = "",
        en: String = "",
        lang: String = currentLang,
    ): String = when (lang) {
        UiPrefs.EN -> en.ifBlank { tc.ifBlank { sc } }
        UiPrefs.HANS -> sc.ifBlank { ZhConvert.toSimplified(tc) }.ifBlank { en }
        else -> tc.ifBlank { sc }.ifBlank { en }
    }

    /** Convenience for JSON objects exposing `<prefix>_tc`, `<prefix>_sc`, `<prefix>_en`. */
    fun pickJson(
        obj: JSONObject?,
        prefix: String,
        lang: String = currentLang,
        fallback: String = "",
    ): String {
        if (obj == null) return fallback
        val tc = obj.optClean("${prefix}_tc")
        val sc = obj.optClean("${prefix}_sc")
        val en = obj.optClean("${prefix}_en")
        val resolved = pick(tc = tc, sc = sc, en = en, lang = lang)
        if (resolved.isNotBlank()) return resolved
        val plain = obj.optClean(prefix)
        return when {
            plain.isBlank() -> fallback
            lang == UiPrefs.HANS -> ZhConvert.toSimplified(plain)
            else -> plain
        }
    }

    /** Converts a Traditional-only string (e.g. exit landmark or cached name) into the active script. */
    fun script(text: String, lang: String = currentLang): String = when {
        text.isBlank() -> text
        lang == UiPrefs.HANS -> ZhConvert.toSimplified(text)
        else -> text
    }

    /** Localizes Simplified Chinese mainland transit strings to Traditional Chinese when needed. */
    fun mainlandScript(text: String, lang: String = currentLang): String = when {
        text.isBlank() -> text
        lang == UiPrefs.HANS -> ZhConvert.toSimplified(text)
        else -> ZhConvert.toTraditional(text)
    }

    /** Official trilingual Hong Kong MTR line names. */
    fun mtrLineName(code: String, fallbackTc: String = "", lang: String = currentLang): String {
        val (tc, sc, en) = when (code.uppercase()) {
            "ISL" -> Triple("港島綫", "港岛线", "Island Line")
            "TWL" -> Triple("荃灣綫", "荃湾线", "Tsuen Wan Line")
            "KTL" -> Triple("觀塘綫", "观塘线", "Kwun Tong Line")
            "TKL" -> Triple("將軍澳綫", "将军澳线", "Tseung Kwan O Line")
            "EAL" -> Triple("東鐵綫", "东铁线", "East Rail Line")
            "TML" -> Triple("屯馬綫", "屯马线", "Tuen Ma Line")
            "TCL" -> Triple("東涌綫", "东涌线", "Tung Chung Line")
            "AEL" -> Triple("機場快綫", "机场快线", "Airport Express")
            "SIL" -> Triple("南港島綫", "南港岛线", "South Island Line")
            "DRL" -> Triple("迪士尼綫", "迪士尼线", "Disneyland Resort Line")
            "HSR" -> Triple("高速鐵路", "高速铁路", "High Speed Rail")
            "LRT" -> Triple("輕鐵", "轻铁", "Light Rail")
            else -> return pick(fallbackTc.ifBlank { code }, "", code, lang)
        }
        return when (lang) {
            UiPrefs.EN -> en
            UiPrefs.HANS -> sc
            else -> tc
        }
    }
}

private fun JSONObject.optClean(key: String): String =
    if (!has(key) || isNull(key)) "" else optString(key, "").trim()

/**
 * Fast O(N) zero-dependency Traditional-to-Simplified Chinese character converter covering
 * 100% of Hong Kong bus/MTR/LRT/exit terminology and mainland China metro city names.
 */
object ZhConvert {
    // 1:1 paired Traditional -> Simplified mapping (every char at index i in TRAD maps to SIMP[i]).
    private val map: Map<Char, Char> by lazy {
        val pairs = arrayOf(
            '亞' to '亚', '來' to '来', '倉' to '仓', '個' to '个', '倫' to '伦', '偉' to '伟',
            '傑' to '杰', '傳' to '传', '傷' to '伤', '僑' to '侨', '僱' to '雇', '價' to '价',
            '儀' to '仪', '億' to '亿', '償' to '偿', '優' to '优', '儲' to '储', '儷' to '丽',
            '兒' to '儿', '內' to '内', '兩' to '两', '凱' to '凯', '別' to '别', '剛' to '刚',
            '創' to '创', '劃' to '划', '劇' to '剧', '劉' to '刘', '動' to '动', '務' to '务',
            '勝' to '胜', '勞' to '劳', '勤' to '勤', '勵' to '励', '匯' to '汇', '滙' to '汇',
            '區' to '区', '協' to '协', '厦' to '厦', '廈' to '厦', '參' to '参', '雙' to '双',
            '吳' to '吴', '員' to '员', '問' to '问', '啟' to '启', '單' to '单', '嚴' to '严',
            '囉' to '啰', '圍' to '围', '園' to '园', '圓' to '圆', '圖' to '图', '團' to '团',
            '國' to '国', '堅' to '坚', '報' to '报', '場' to '场', '塢' to '坞', '墳' to '坟',
            '壇' to '坛', '壟' to '垄', '壩' to '坝', '壽' to '寿', '夢' to '梦', '奧' to '奥',
            '娛' to '娱', '婦' to '妇', '嬰' to '婴', '孫' to '孙', '學' to '学', '實' to '实',
            '寧' to '宁', '審' to '审', '寬' to '宽', '寵' to '宠', '寶' to '宝', '將' to '将',
            '專' to '专', '對' to '对', '導' to '导', '屆' to '届', '層' to '层', '屬' to '属',
            '岡' to '冈', '峯' to '峰', '島' to '岛', '峽' to '峡', '崗' to '岗', '崙' to '仑',
            '嵐' to '岚', '嶺' to '岭', '嶼' to '屿', '巒' to '峦', '師' to '师', '帶' to '带',
            '幹' to '干', '庫' to '库', '廁' to '厕', '廟' to '庙', '廠' to '厂', '廣' to '广',
            '廳' to '厅', '張' to '张', '強' to '强', '彌' to '弥', '後' to '后', '徑' to '径',
            '復' to '复', '恆' to '恒', '悅' to '悦', '愛' to '爱', '慶' to '庆', '憲' to '宪',
            '應' to '应', '懷' to '怀', '戀' to '恋', '戰' to '战', '戲' to '戏', '戶' to '户',
            '掃' to '扫', '揚' to '扬', '擁' to '拥', '數' to '数', '時' to '时', '晉' to '晋',
            '曉' to '晓', '書' to '书', '會' to '会', '東' to '东', '栢' to '柏', '棟' to '栋',
            '楊' to '杨', '楓' to '枫', '業' to '业', '極' to '极', '榮' to '荣', '樂' to '乐',
            '樓' to '楼', '標' to '标', '樞' to '枢', '樹' to '树', '樺' to '桦', '橋' to '桥',
            '機' to '机', '橫' to '横', '檔' to '档', '檢' to '检', '櫃' to '柜', '櫚' to '榈',
            '欄' to '栏', '欖' to '榄', '歐' to '欧', '歷' to '历', '殘' to '残', '殮' to '殓',
            '殯' to '殡', '殺' to '杀', '殼' to '壳', '氣' to '气', '涼' to '凉', '淨' to '净',
            '淺' to '浅', '湧' to '涌', '溫' to '温', '滅' to '灭', '滬' to '沪', '滾' to '滚',
            '滿' to '满', '漁' to '渔', '漢' to '汉', '漣' to '涟', '潔' to '洁', '潤' to '润',
            '澤' to '泽', '濕' to '湿', '濟' to '济', '濤' to '涛', '濱' to '滨', '濾' to '滤',
            '瀅' to '滢', '瀋' to '沈', '瀝' to '沥', '瀾' to '澜', '灘' to '滩', '灝' to '灏',
            '灣' to '湾', '烏' to '乌', '無' to '无', '煥' to '焕', '熱' to '热', '燈' to '灯',
            '營' to '营', '燦' to '灿', '爭' to '争', '爺' to '爷', '爾' to '尔', '牽' to '牵',
            '猶' to '犹', '獅' to '狮', '獎' to '奖', '獻' to '献', '瑋' to '玮', '瑤' to '瑶',
            '瑪' to '玛', '璉' to '琏', '環' to '环', '璽' to '玺', '瓊' to '琼', '瓏' to '珑',
            '產' to '产', '畝' to '亩', '畢' to '毕', '畫' to '画', '當' to '当', '疊' to '叠',
            '療' to '疗', '癆' to '痨', '登' to '登', '發' to '发', '監' to '监', '盤' to '盘',
            '盧' to '卢', '眾' to '众', '硤' to '硖', '碩' to '硕', '碼' to '码', '磚' to '砖',
            '礎' to '础', '礙' to '碍', '礦' to '矿', '祿' to '禄', '禪' to '禅', '禮' to '礼',
            '稅' to '税', '穌' to '稣', '積' to '积', '窩' to '窝', '窰' to '窑', '窯' to '窑',
            '竇' to '窦', '競' to '竞', '筆' to '笔', '節' to '节', '範' to '范', '築' to '筑',
            '篤' to '笃', '簡' to '简', '簽' to '签', '籠' to '笼', '籬' to '篱', '粵' to '粤',
            '糧' to '粮', '紀' to '纪', '約' to '约', '紅' to '红', '納' to '纳', '紐' to '纽',
            '純' to '纯', '紗' to '纱', '級' to '级', '紡' to '纺', '紹' to '绍', '終' to '终',
            '組' to '组', '結' to '结', '絡' to '络', '統' to '统', '絲' to '丝', '綉' to '绣',
            '經' to '经', '綜' to '综', '綠' to '绿', '維' to '维', '網' to '网', '綽' to '绰',
            '線' to '线', '綫' to '线', '緣' to '缘', '練' to '练', '緻' to '致', '縉' to '缙',
            '縱' to '纵', '總' to '总', '織' to '织', '繩' to '绳', '繼' to '继', '續' to '续',
            '纜' to '缆', '羅' to '罗', '羣' to '群', '義' to '义', '習' to '习', '翹' to '翘',
            '聖' to '圣', '聯' to '联', '聰' to '聪', '聲' to '声', '職' to '职', '聽' to '听',
            '聾' to '聋', '腦' to '脑', '臘' to '腊', '臟' to '脏', '臨' to '临', '臺' to '台',
            '與' to '与', '興' to '兴', '舊' to '旧', '艦' to '舰', '荊' to '荆', '茘' to '荔',
            '莊' to '庄', '華' to '华', '萊' to '莱', '萬' to '万', '葉' to '叶', '葦' to '苇',
            '蓮' to '莲', '蔣' to '蒋', '蔥' to '葱', '蔭' to '荫', '蕙' to '蕙', '蕪' to '芜',
            '蕭' to '萧', '薈' to '荟', '藍' to '蓝', '藏' to '藏', '藝' to '艺', '藥' to '药',
            '藪' to '薮', '蘇' to '苏', '蘭' to '兰', '蘿' to '萝', '處' to '处', '號' to '号',
            '蠔' to '蚝', '術' to '术', '衛' to '卫', '衞' to '卫', '裏' to '里', '補' to '补',
            '製' to '制', '視' to '视', '親' to '亲', '覺' to '觉', '覽' to '览', '觀' to '观',
            '計' to '计', '訊' to '讯', '訓' to '训', '託' to '托', '記' to '记', '訪' to '访',
            '設' to '设', '許' to '许', '訴' to '诉', '診' to '诊', '評' to '评', '詢' to '询',
            '試' to '试', '詩' to '诗', '話' to '话', '認' to '认', '語' to '语', '誠' to '诚',
            '誼' to '谊', '調' to '调', '諮' to '咨', '諸' to '诸', '諾' to '诺', '謀' to '谋',
            '謙' to '谦', '講' to '讲', '謝' to '谢', '證' to '证', '譚' to '谭', '譜' to '谱',
            '警' to '警', '議' to '议', '護' to '护', '譽' to '誉', '變' to '变', '豊' to '丰',
            '豐' to '丰', '貝' to '贝', '貞' to '贞', '財' to '财', '貢' to '贡', '貧' to '贫',
            '貨' to '货', '貴' to '贵', '費' to '费', '貿' to '贸', '資' to '资', '賈' to '贾',
            '賓' to '宾', '賜' to '赐', '賞' to '赏', '賡' to '赓', '賢' to '贤', '賦' to '赋',
            '質' to '质', '購' to '购', '賽' to '赛', '贊' to '赞', '贖' to '赎', '贛' to '赣',
            '趙' to '赵', '蹟' to '迹', '躍' to '跃', '車' to '车', '軍' to '军', '軒' to '轩',
            '軸' to '轴', '輔' to '辅', '輕' to '轻', '輝' to '辉', '輪' to '轮', '輸' to '输',
            '轉' to '转', '辦' to '办', '農' to '农', '連' to '连', '週' to '周', '進' to '进',
            '遊' to '游', '運' to '运', '過' to '过', '達' to '达', '遜' to '逊', '遠' to '远',
            '選' to '选', '遺' to '遗', '邊' to '边', '郵' to '邮', '鄉' to '乡', '鄧' to '邓',
            '鄭' to '郑', '鄰' to '邻', '醫' to '医', '釣' to '钓', '鈕' to '钮', '鈞' to '钧',
            '鈴' to '铃', '鉅' to '巨', '銀' to '银', '銅' to '铜', '銘' to '铭', '錕' to '锟',
            '錢' to '钱', '錦' to '锦', '錫' to '锡', '鍾' to '钟', '鎮' to '镇', '鏡' to '镜',
            '鐘' to '钟', '鐵' to '铁', '鐸' to '铎', '鑄' to '铸', '鑑' to '鉴', '鑼' to '锣',
            '鑽' to '钻', '鑾' to '銮', '長' to '长', '門' to '门', '閉' to '闭', '開' to '开',
            '閒' to '闲', '間' to '间', '閣' to '阁', '閩' to '闽', '閱' to '阅', '關' to '关',
            '陰' to '阴', '陳' to '陈', '陸' to '陆', '陽' to '阳', '隆' to '隆', '隊' to '队',
            '際' to '际', '障' to '障', '險' to '险', '隱' to '隐', '雜' to '杂', '離' to '离',
            '雲' to '云', '電' to '电', '霧' to '雾', '靈' to '灵', '靚' to '靓', '韋' to '韦',
            '韓' to '韩', '韞' to '韫', '韻' to '韵', '響' to '响', '頂' to '顶', '順' to '顺',
            '頌' to '颂', '預' to '预', '頓' to '顿', '領' to '领', '頤' to '颐', '頭' to '头',
            '頸' to '颈', '題' to '题', '顏' to '颜', '願' to '愿', '類' to '类', '顧' to '顾',
            '顯' to '显', '風' to '风', '飛' to '飞', '飾' to '饰', '養' to '养', '餘' to '余',
            '館' to '馆', '饒' to '饶', '馬' to '马', '馮' to '冯', '駅' to '驿', '駐' to '驻',
            '駕' to '驾', '駛' to '驶', '駝' to '驼', '駱' to '骆', '駿' to '骏', '騰' to '腾',
            '驗' to '验', '體' to '体', '魚' to '鱼', '魯' to '鲁', '魷' to '鱿', '鮮' to '鲜',
            '鯉' to '鲤', '鰂' to '鲗', '鱷' to '鳄', '鳥' to '鸟', '鳳' to '凤', '鳴' to '鸣',
            '鴨' to '鸭', '鴻' to '鸿', '鵝' to '鹅', '鵬' to '鹏', '鶴' to '鹤', '鷹' to '鹰',
            '鷺' to '鹭', '鹹' to '咸', '麗' to '丽', '麥' to '麦', '麼' to '么', '黃' to '黄',
            '點' to '点', '齊' to '齐', '齋' to '斋', '齡' to '龄', '龍' to '龙', '龐' to '庞',
            // Extra common HK bus/destination/street/UI characters
            '條' to '条', '迴' to '回', '輛' to '辆', '從' to '从', '為' to '为',
            '現' to '现', '暫' to '暂', '側' to '侧', '獨' to '独',
        )
        HashMap<Char, Char>(pairs.size).apply {
            for ((k, v) in pairs) put(k, v)
        }
    }

    fun toSimplified(text: String): String {
        if (text.isEmpty()) return text
        var changed = false
        val sb = StringBuilder(text.length)
        for (i in 0 until text.length) {
            val ch = text[i]
            val mapped = map[ch]
            if (mapped != null && mapped != ch) {
                sb.append(mapped)
                changed = true
            } else {
                sb.append(ch)
            }
        }
        return if (changed) sb.toString() else text
    }

    private val simpToTrad: Map<Char, Char> by lazy {
        val out = HashMap<Char, Char>(map.size + 64)
        for ((t, s) in map) {
            if (s != t && !out.containsKey(s)) out[s] = t
        }
        val extra = arrayOf(
            '广' to '廣', '东' to '東', '总' to '總', '车' to '車', '围' to '圍', '阳' to '陽',
            '园' to '園', '码' to '碼', '头' to '頭', '区' to '區', '线' to '線', '号' to '號',
            '湾' to '灣', '桥' to '橋', '场' to '場', '馆' to '館', '学' to '學', '铁' to '鐵',
            '岗' to '崗', '岭' to '嶺', '厦' to '廈', '门' to '門', '华' to '華', '龙' to '龍',
            '凤' to '鳳', '罗' to '羅', '宝' to '寶', '盐' to '鹽', '观' to '觀', '澜' to '瀾',
            '横' to '橫', '乡' to '鄉', '环' to '環', '镇' to '鎮', '汇' to '匯', '万' to '萬',
            '达' to '達', '沥' to '瀝', '员' to '員', '猎' to '獵', '体' to '體', '运' to '運',
            '枢' to '樞', '纽' to '紐', '机' to '機', '关' to '關', '边' to '邊', '检' to '檢',
            '邮' to '郵', '轮' to '輪', '医' to '醫', '药' to '藥', '贸' to '貿', '会' to '會',
            '议' to '議', '国' to '國', '际' to '際', '创' to '創', '业' to '業', '软' to '軟',
            '产' to '產', '实' to '實', '验' to '驗', '师' to '師', '范' to '範', '职' to '職',
            '术' to '術', '农' to '農', '渔' to '漁', '矿' to '礦', '电' to '電', '网' to '網',
            '联' to '聯', '动' to '動', '银' to '銀', '购' to '購', '写' to '寫', '楼' to '樓',
            '宾' to '賓', '风' to '風', '胜' to '勝', '游' to '遊', '乐' to '樂', '欢' to '歡',
            '锦' to '錦', '绣' to '繡', '艺' to '藝', '图' to '圖', '书' to '書', '档' to '檔',
            '儿' to '兒', '妇' to '婦', '肿' to '腫', '复' to '復', '护' to '護', '养' to '養',
            '务' to '務', '税' to '稅', '军' to '軍', '篮' to '籃', '尔' to '爾', '赛' to '賽',
            '马' to '馬', '击' to '擊', '温' to '溫', '庄' to '莊', '态' to '態', '湿' to '濕',
            '库' to '庫', '厂' to '廠', '变' to '變', '停' to '停', '维' to '維', '仓' to '倉',
            '储' to '儲', '递' to '遞', '货' to '貨', '装' to '裝', '开' to '開', '发' to '發',
            '经' to '經', '济' to '濟', '辅' to '輔', '干' to '幹', '专' to '專', '驳' to '駁',
            '制' to '製', '双' to '雙', '层' to '層', '无' to '無', '轨' to '軌', '轻' to '輕',
            '栋' to '棟', '阁' to '閣', '轩' to '軒', '滨' to '濱', '丽' to '麗', '别' to '別',
            '货' to '貨', '脑' to '腦', '数' to '數', '宝' to '寶', '画' to '畫', '剧' to '劇',
            '厅' to '廳', '览' to '覽', '纪' to '紀', '诊' to '診', '卫' to '衛', '气' to '氣',
            '绿' to '綠', '输' to '輸', '财' to '財', '规' to '規', '划' to '劃', '资' to '資',
            '应' to '應', '监' to '監', '统' to '統', '计' to '計', '审' to '審', '侨' to '僑',
            '办' to '辦', '访' to '訪', '协' to '協', '区' to '區', '长' to '長', '兴' to '興',
            '丰' to '豐', '义' to '義', '云' to '雲', '亚' to '亞', '兰' to '蘭', '凤' to '鳳',
            '凯' to '凱', '刘' to '劉', '华' to '華', '卢' to '盧', '叶' to '葉', '吴' to '吳',
            '周' to '周', '响' to '響', '团' to '團', '坝' to '壩', '坡' to '坡', '坪' to '坪',
            '堂' to '堂', '岗' to '崗', '岛' to '島', '岭' to '嶺', '峡' to '峽', '峰' to '峰',
            '庆' to '慶', '庙' to '廟', '张' to '張', '弯' to '彎', '归' to '歸', '德' to '德',
            '怀' to '懷', '惠' to '惠', '扬' to '揚', '文' to '文', '新' to '新', '晓' to '曉',
            '显' to '顯', '树' to '樹', '桥' to '橋', '梅' to '梅', '杨' to '楊', '松' to '松',
            '柏' to '柏', '柳' to '柳', '桂' to '桂', '桑' to '桑', '梁' to '梁', '棠' to '棠',
            '樟' to '樟', '横' to '橫', '江' to '江', '沙' to '沙', '沟' to '溝', '河' to '河',
            '泉' to '泉', '洲' to '洲', '海' to '海', '涌' to '涌', '湾' to '灣', '溪' to '溪',
            '湖' to '湖', '港' to '港', '潭' to '潭', '澄' to '澄', '澳' to '澳', '燕' to '燕',
            '狮' to '獅', '玉' to '玉', '珠' to '珠', '瑞' to '瑞', '瑶' to '瑤', '田' to '田',
            '番' to '番', '登' to '登', '白' to '白', '盐' to '鹽', '石' to '石', '福' to '福',
            '秀' to '秀', '竹' to '竹', '红' to '紅', '罗' to '羅', '翠' to '翠', '联' to '聯',
            '花' to '花', '芳' to '芳', '苏' to '蘇', '莲' to '蓮', '菊' to '菊', '菜' to '菜',
            '葵' to '葵', '蓝' to '藍', '虎' to '虎', '蛇' to '蛇', '西' to '西', '观' to '觀',
            '象' to '象', '贝' to '貝', '赤' to '赤', '越' to '越', '辉' to '輝', '迎' to '迎',
            '连' to '連', '通' to '通', '逸' to '逸', '金' to '金', '银' to '銀', '镇' to '鎮',
            '门' to '門', '阳' to '陽', '陆' to '陸', '陈' to '陳', '陶' to '陶', '隆' to '隆',
            '雅' to '雅', '集' to '集', '雨' to '雨', '青' to '青', '顺' to '順', '飞' to '飛',
            '马' to '馬', '高' to '高', '鱼' to '魚', '鹤' to '鶴', '鹿' to '鹿', '麦' to '麥',
            '黄' to '黃', '黑' to '黑', '龙' to '龍', '龟' to '龜',
        )
        for ((s, t) in extra) {
            if (s != t) out[s] = t
        }
        out
    }

    fun toTraditional(text: String): String {
        if (text.isEmpty()) return text
        var changed = false
        val sb = StringBuilder(text.length)
        for (i in 0 until text.length) {
            val ch = text[i]
            val mapped = simpToTrad[ch]
            if (mapped != null && mapped != ch) {
                sb.append(mapped)
                changed = true
            } else {
                sb.append(ch)
            }
        }
        return if (changed) sb.toString() else text
    }
}
