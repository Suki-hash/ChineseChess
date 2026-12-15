package com.sukihash.chinesechess

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity:Activity() {
    private val game=XiangqiGame()
    private lateinit var status:TextView
    private lateinit var board:BoardView
    private lateinit var ip:EditText
    private val main=Handler(Looper.getMainLooper())
    private var mode="双人"
    private val lan=LanManager({m->main.post {
        if(game.play(m)) { board.invalidate(); status.text=game.message }
    }},{s->main.post{status.text=s}})
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(12,10,12,10);setBackgroundColor(0xFFFFE8C4.toInt())}
        status=TextView(this).apply{text="红方先行";textSize=18f;gravity=Gravity.CENTER;setPadding(4,8,4,8)}
        root.addView(status,LinearLayout.LayoutParams(-1,-2))
        board=BoardView(this,game){m->
            if(mode=="局域网") lan.send(m)
            status.text=game.message
            board.invalidate()
            if(mode=="人机" && !game.redTurn && !game.finished) main.postDelayed({
                val ai=game.chooseAiMove()
                if(ai!=null) game.play(ai)
                board.invalidate();status.text=game.message
            },450)
        }
        root.addView(board,LinearLayout.LayoutParams(-1,0,1f))
        val modes=LinearLayout(this).apply{gravity=Gravity.CENTER}
        listOf("双人","人机","局域网").forEach { label->modes.addView(Button(this).apply{text=label;setOnClickListener{mode=label;board.localSide=1;game.reset();status.text="$label · 红方先行";board.invalidate()}}) }
        root.addView(modes)
        ip=EditText(this).apply{hint="对方局域网 IP";setSingleLine(true)}
        root.addView(ip)
        val net=LinearLayout(this).apply{gravity=Gravity.CENTER}
        net.addView(Button(this).apply{text="创建房间";setOnClickListener{mode="局域网";board.localSide=1;game.reset();board.invalidate();lan.host();status.text="等待连接（本机 TCP 39876）"}})
        net.addView(Button(this).apply{text="加入房间";setOnClickListener{mode="局域网";board.localSide=-1;game.reset();status.text="黑方 · 等待红方先行";board.invalidate();lan.connect(ip.text.toString().trim())}})
        root.addView(net)
        root.addView(Button(this).apply{text="重新开始";setOnClickListener{game.reset();board.invalidate();status.text="红方先行"}})
        setContentView(root)
    }
    override fun onDestroy(){lan.close();super.onDestroy()}
}
