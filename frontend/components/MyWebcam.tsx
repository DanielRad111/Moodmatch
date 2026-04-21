'use client';

import {useRef, useEffect} from 'react';

export default function MyWebcam(){
    const videoRef = useRef<HTMLVideoElement>(null);

    useEffect(() => {
        const startCamera = async() => {
            try {
                const stream = await navigator.mediaDevices.getUserMedia({video: {width: 640, height: 480}});

                if(videoRef.current){
                    videoRef.current.srcObject = stream;
                }
            } catch(err){
                console.error("Eroare la accesarea camerei: ", err);
            }
        };

        startCamera();
    }, []);

    return (
        <div className = "flex flex-col items-center gap-4">
            <h2 className = "text-2xl font-bold text-gray-800">Camera mea</h2>
            <video
                ref = {videoRef}
                autoPlay
                playsInline
                muted
                className='rounded-lg border-4 border-blue-500 shadow-lg'
            />
        </div>
    )
}