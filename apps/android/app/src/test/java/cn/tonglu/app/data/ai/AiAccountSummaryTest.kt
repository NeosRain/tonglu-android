package cn.tonglu.app.data.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiAccountSummaryTest {
    @Test fun `未配置时提示未设置`() {
        // 场景：首次打开通用设置，摘要提示尚未设置和可用功能。
        assertEquals("未设置 · 用于刷题出题、英语讲解等", aiAccountSummary(AiAccountConfig()))
    }

    @Test fun `配置好时显示厂商和模型`() {
        // 场景：DeepSeek 已填密钥和模型，摘要显示厂商与模型。
        val config = AiAccountConfig(apiKey = "fixture", model = "deepseek-flash")
        assertEquals("DeepSeek · deepseek-flash", aiAccountSummary(config))
    }

    @Test fun `本地服务无密钥也算配置好`() {
        // 场景：本地服务只填地址和模型，摘要仍显示模型。
        val config = AiAccountConfig("local", "http://127.0.0.1:11434/v1", "qwen3:4b")
        assertEquals("本地服务 · qwen3:4b", aiAccountSummary(config))
    }

    @Test fun `缺模型时提示未选模型`() {
        // 场景：DeepSeek 已填密钥但模型留空，摘要提示还要选模型。
        val config = AiAccountConfig(apiKey = "fixture", model = "")
        assertEquals("DeepSeek · 未选模型", aiAccountSummary(config))
    }

    @Test fun `自定义厂商显示主机名`() {
        // 场景：自定义地址含端口和路径，摘要只用主机名区分厂商。
        val config = AiAccountConfig("custom", "https://api.example.com:8443/v1", "m1", "fixture")
        assertEquals("自定义 · api.example.com · m1", aiAccountSummary(config))
    }
}
