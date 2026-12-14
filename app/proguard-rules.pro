# 归仓没有第三方依赖，R8 只需处理本工程代码与 Kotlin 标准库。
# 保留行号信息便于阅读崩溃堆栈，不影响体积。
-keepattributes SourceFile,LineNumberTable

# Kotlin 标准库自带的可选引用在纯 Android 运行时不存在，忽略即可。
-dontwarn kotlin.**
