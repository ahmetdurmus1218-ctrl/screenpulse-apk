#!/bin/bash
# English recordings -> frames_en/<scene>/%04d.jpg at 60 fps, status bar painted over (same as extract.sh)
set -e
ex() { id=$1; clip=$2; in=$3; out=$4; dur=$5; mode=${6:-row}
  rm -rf frames_en/$id; mkdir -p frames_en/$id
  len=$(python3 -c "print($out-$in)"); f=$(python3 -c "print($dur/($out-$in))")
  if [ $mode = row ]; then src="crop=1080:3:0:146,scale=1080:146,boxblur=luma_radius=30:luma_power=3:chroma_radius=15:chroma_power=3"; else src="crop=8:146:0:0,scale=1080:146"; fi
  ffmpeg -v error -ss $in -t $len -i rec_en/$clip.mp4 -filter_complex \
    "[0:v]setpts=$f*(PTS-STARTPTS),fps=60,split[a][b];[b]$src,format=rgba,geq=r='r(X,Y)':g='g(X,Y)':b='b(X,Y)':a='if(lt(Y,116),255,255*(146-Y)/30)'[p];[a][p]overlay=0:0" \
    -q:v 3 frames_en/$id/%04d.jpg
  echo "$id $(ls frames_en/$id | wc -l)"
}
ex home    e1 0.0  2.0  4 row
ex detail  e1 10.3 15.3 6 row
ex pattern e1 20.3 24.5 4 row
ex curve   e2 0.0  3.0  4 row
ex charge  e2 5.3  7.6  4 row
ex ratio   e2 8.8  12.0 4 row
ex apps    e2 13.3 16.0 4 row
ex info    e1 2.4  6.4  4 col
