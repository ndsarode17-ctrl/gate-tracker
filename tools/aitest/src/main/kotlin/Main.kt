import com.ns.gatetracker.LocalLlm
import org.json.*
import java.io.File
fun main() {
    val t0 = System.currentTimeMillis()
    val llm = LocalLlm("model.litertlm", false, "cache")
    println("LOAD ${System.currentTimeMillis() - t0} ms")
    val a = JSONArray(File("requests.json").readText())
    for (k in 0 until a.length()) {
        val o = a.getJSONObject(k); val t = System.currentTimeMillis()
        val r = try { llm.ask(o.getJSONObject("req")) {}.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").toString() } catch (e: Throwable) { "ERROR $e" }
        println("Q ${o.getString("q")}  [want ${o.getString("want")}]\nA $r\n  ${System.currentTimeMillis() - t} ms")
    }
    llm.close()
}
