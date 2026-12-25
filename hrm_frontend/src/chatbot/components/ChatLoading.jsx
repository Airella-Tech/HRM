import { useEffect, useState } from "react";

function ChatLoading() {
  const [seconds, setSeconds] = useState(0);

  useEffect(() => {
    const timer = setInterval(() => setSeconds((value) => value + 1), 1000);
    return () => clearInterval(timer);
  }, []);

  let label = "Assistant is typing...";
  if (seconds >= 45) {
    label = "Still working. This is taking much longer than usual...";
  } else if (seconds >= 15) {
    label = "This is taking longer than usual. Please wait...";
  }

  return (
    <div className="flex items-center gap-2 px-3 py-2">
      <div className="flex gap-1">
        {[0, 1, 2].map((item) => (
          <span
            key={item}
            className="h-2 w-2 animate-bounce rounded-full bg-sky-500"
            style={{ animationDelay: `${item * 150}ms` }}
          />
        ))}
      </div>

      <span className="text-xs text-slate-500">{label}</span>
    </div>
  );
}

export default ChatLoading;