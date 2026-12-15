package com.sukihash.chinesechess

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

class BoardView(context:Context, private val game:XiangqiGame, private val onMove:(Move)->Unit):View(context) {\n    var localSide: Int = 1
    private val line=Paint(3).apply{color=Color.rgb(75,45,25);strokeWidth=3f}
    private val fill=Paint(3).apply{color=Color.rgb(239,205,150)}
    private val red=Paint(3).apply{color=Color.rgb(175,25,25);textAlign=Paint.Align.CENTER;typeface=android.graphics.Typeface.DEFAULT_BOLD}
    private val black=Paint(3).apply{color=Color.rgb(35,35,35);textAlign=Paint.Align.CENTER;typeface=android.graphics.Typeface.DEFAULT_BOLD}
    private val highlight=Paint(3).apply{color=Color.rgb(40,140,70);style=Paint.Style.STROKE;strokeWidth=5f}
    private val chars=mapOf('K' to "帅",'A' to "仕",'E' to "相",'H' to "马",'R' to "车",'C' to "炮",'P' to "兵",'k' to "将",'a' to "士",'e' to "象",'h' to "马",'r' to "车",'c' to "炮",'p' to "卒")
    private var cell=0f; private var left=0f; private var top=0f
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        val w=width.toFloat(); val h=height.toFloat()
        cell=min((w-32f)/8f,(h-32f)/9f); left=(w-cell*8)/2; top=(h-cell*9)/2
        canvas.drawColor(Color.rgb(239,205,150))
        for(r in 0..9) canvas.drawLine(left,top+r*cell,left+8*cell,top+r*cell,line)
        for(c in 0..8) {
            canvas.drawLine(left+c*cell,top,left+c*cell,top+4*cell,line)
            canvas.drawLine(left+c*cell,top+5*cell,left+c*cell,top+9*cell,line)
        }
        canvas.drawLine(left,top+4*cell,left,top+5*cell,line); canvas.drawLine(left+8*cell,top+4*cell,left+8*cell,top+5*cell,line)
        canvas.drawLine(left+3*cell,top,left+5*cell,top+2*cell,line); canvas.drawLine(left+5*cell,top,left+3*cell,top+2*cell,line)
        canvas.drawLine(left+3*cell,top+7*cell,left+5*cell,top+9*cell,line); canvas.drawLine(left+5*cell,top+7*cell,left+3*cell,top+9*cell,line)
        game.lastMove?.let { m -> canvas.drawCircle(left+m.tc*cell,top+m.tr*cell,cell*.43f,highlight) }
        game.selected?.let { (r,c)->canvas.drawCircle(left+c*cell,top+r*cell,cell*.46f,highlight) }
        for(r in 0..9) for(c in 0..8) {
            val p=game.board[r][c] ?: continue
            val x=left+c*cell; val y=top+r*cell
            canvas.drawCircle(x,y,cell*.39f,fill)
            canvas.drawCircle(x,y,cell*.39f,line)
            val paint=if(p.side==1)red else black
            paint.textSize=cell*.53f
            canvas.drawText(chars[p.kind] ?: "?",x,y+cell*.18f,paint)
        }
    }
    override fun onTouchEvent(event:MotionEvent):Boolean {
        if(event.action!=MotionEvent.ACTION_UP)return true
        val c=((event.x-left)/cell+.5f).toInt(); val r=((event.y-top)/cell+.5f).toInt()
        if(r !in 0..9 || c !in 0..8)return true
        val chosen=game.selected
        if(chosen==null) {
            val p=game.board[r][c]
            if(p!=null && p.side==localSide && game.redTurn==(localSide==1)) game.selected=r to c
        } else {
            val move=Move(chosen.first,chosen.second,r,c)
            if(game.play(move)) onMove(move)
            else {
                val p=game.board[r][c]
                game.selected=if(p?.side==localSide && game.redTurn==(localSide==1)) r to c else null
            }
        }
        invalidate(); return true
    }
}
