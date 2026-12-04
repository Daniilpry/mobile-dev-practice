package ua.kpi.substation.pw03

import android.content.Context
import android.util.Log
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import ua.kpi.substation.pw03.data.local.InMemoryLocalDataSource
import ua.kpi.substation.pw03.data.local.SharedPrefsTokenStorage
import ua.kpi.substation.pw03.data.mock.MockServerInterceptor
import ua.kpi.substation.pw03.data.mock.MockServerState
import ua.kpi.substation.pw03.data.remote.*
import ua.kpi.substation.pw03.data.repo.*

/**
 * Простий ручний DI-контейнер: збирає весь граф залежностей в одному місці.
 * Ланцюг OkHttp: AuthInterceptor (додає токен) → MockServerInterceptor (відповідає замість сервера).
 */
class AppContainer(context: Context) {
    val mock = MockServerState()
    val errorLog = ErrorLog(sink = { Log.e("PW3", it) })
    val tokenStorage = SharedPrefsTokenStorage(context)

    private val client = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor(tokenStorage))
        .addInterceptor(MockServerInterceptor(mock))
        .build()

    private val api: SubstationApi = Retrofit.Builder()
        .baseUrl("http://mock.substation.local/api/") // фіктивна адреса: запити перехоплює мок
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(SubstationApi::class.java)

    private val remote: RemoteDataSource = RetrofitRemoteDataSource(api)
    private val caller = ApiCaller(SimulatedConnectivity(mock), errorLog)

    val substations = SubstationRepository(remote, InMemoryLocalDataSource(), caller)
    val auth = AuthRepository(remote, tokenStorage, caller)
    val telemetry = TelemetryRepository(remote, auth, caller)
}
