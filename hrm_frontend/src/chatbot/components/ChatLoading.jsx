
function ChatLoading() {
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

      <span className="text-xs text-slate-500">
        Assistant is typing...
      </span>
    </div>
  );
}

export default ChatLoading;
