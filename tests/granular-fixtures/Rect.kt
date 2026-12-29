package android.graphics
class Rect(var left:Int=0,var top:Int=0,var right:Int=0,var bottom:Int=0){
 constructor(o:Rect):this(o.left,o.top,o.right,o.bottom)
 val isEmpty:Boolean get()=right<=left || bottom<=top
 fun width()=right-left
 fun height()=bottom-top
 fun centerX()=(right+left)/2
 fun centerY()=(bottom+top)/2
 fun contains(x:Int,y:Int)=left<=x && x<right && top<=y && y<bottom
 fun contains(o:Rect)=!isEmpty && left<=o.left && top<=o.top && right>=o.right && bottom>=o.bottom
 companion object { fun intersects(a:Rect,b:Rect)=a.left<b.right && b.left<a.right && a.top<b.bottom && b.top<a.bottom }
 fun set(o:Rect){left=o.left;top=o.top;right=o.right;bottom=o.bottom}
 fun intersect(o:Rect):Boolean{val l=maxOf(left,o.left);val t=maxOf(top,o.top);val r=minOf(right,o.right);val b=minOf(bottom,o.bottom);if(l>=r||t>=b)return false;left=l;top=t;right=r;bottom=b;return true}
}
