# On the device: writes down what every thread does each time the main thread has not been idle for a second.
logcat -v epoch -s Choreographer Avatar3D ActivityManager:E > /data/local/tmp/log.txt &
n=0
while true; do
  p=$(pidof com.esf.calisthenics)
  if [ -z "$p" ]; then sleep 0.5; continue; fi
  c=run; read c rest < /proc/$p/task/$p/syscall
  case "$c" in 281|232|441) n=0;; *) n=$((n+1));; esac
  if [ $n -ge 5 ]; then
    echo "@@ $(date +%s.%N) $p $c"; timeout 30 debuggerd -b $p; echo "@@ end $(date +%s.%N)"; n=0
  fi
  sleep 0.2
done
