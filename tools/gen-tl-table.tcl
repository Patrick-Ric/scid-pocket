# Erzeugt Vergleichswerte aus dem Tcl-Code von Scid vs PC fuer die Tests in chess (TrafficLightTest).
# Aufruf: tclsh tools/gen-tl-table.tcl <scid-tcl-ordner> > chess/src/test/resources/scid-formulas.txt
set dir [lindex $argv 0]
proc extract {file name} {
  set f [open $file]; set src [read $f]; close $f
  set start [string first "\nproc $name " $src]
  set end [string first [format "\n%c\n" 125] $src $start]
  uplevel #0 [string range $src $start [expr {$end + 2}]]
}
extract $dir/board.tcl eval2tlcolor
extract $dir/tools/analysis.tcl drop2tl
extract $dir/tools/analysis.tcl gameAccuracy
for {set i -700} {$i <= 700} {incr i 7} {
  set e [expr {$i / 100.0}]
  puts "eval $e [eval2tlcolor $e]"
}
for {set i 0} {$i <= 400} {incr i 3} {
  set d [expr {$i / 100.0}]
  puts "drop $d [format %.6f [drop2tl $d]] [eval2tlcolor [drop2tl $d]]"
}
expr {srand(7)}
for {set g 0} {$g < 40} {incr g} {
  set n [expr {3 + int(rand() * 120)}]
  set scores {}
  set s 0.15
  for {set i 0} {$i < $n} {incr i} {
    if {$g % 5 == 4 && rand() < 0.1} { lappend scores {} ; continue }
    lappend scores [format %.2f $s]
    set s [expr {$s + (rand() - 0.5) * (rand() < 0.15 ? 6 : 0.8)}]
  }
  set sw [expr {$g % 3 != 0}]
  set acc [gameAccuracy $scores $sw]
  puts "acc $sw [join [lmap x $scores {expr {$x eq {} ? {-} : $x}}] ,] [lmap a $acc {expr {$a eq {} ? {-} : [format %.6f $a]}}]"
}
