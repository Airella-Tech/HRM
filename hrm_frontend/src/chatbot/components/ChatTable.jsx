
function ChatTable({ title, columns = [], rows = [], note }) {
  return (
    <div className="mt-2 w-full overflow-hidden rounded-xl border border-slate-200 bg-white">
      {title && (
        <div className="border-b border-slate-200 px-3 py-2">
          <h4 className="text-sm font-semibold text-slate-800">
            {title}
          </h4>
        </div>
      )}

      <div className="overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              {columns.map((column) => (
                <th
                  key={column.key}
                  className="whitespace-nowrap px-3 py-2 font-semibold"
                >
                  {column.label}
                </th>
              ))}
            </tr>
          </thead>

          <tbody className="divide-y divide-slate-100">
            {rows.map((row, rowIndex) => (
              <tr key={row.id ?? rowIndex}>
                {columns.map((column) => (
                  <td
                    key={column.key}
                    className="px-3 py-2 text-slate-700"
                  >
                    {row[column.key] ?? "-"}
                  </td>
                ))}
              </tr>
            ))}

            {rows.length === 0 && (
              <tr>
                <td
                  colSpan={columns.length || 1}
                  className="px-3 py-4 text-center text-slate-500"
                >
                  No records found.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      {note && (
        <p className="border-t border-slate-100 px-3 py-2 text-xs text-slate-500">
          {note}
        </p>
      )}
    </div>
  );
}

export default ChatTable;
