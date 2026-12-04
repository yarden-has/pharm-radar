package il.co.pharmradar.data.remote

class UpstreamError(
    val chain: String,
    override val message: String,
    val statusCode: Int? = null,
) : Exception(message)
